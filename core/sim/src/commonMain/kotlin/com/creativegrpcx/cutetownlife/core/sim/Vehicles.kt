package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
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

    /** A multicab (CTL-1010): a Town vehicle ordered from the City, 400 kg, a driver's license to ride it. */
    MULTICAB,

    /** A jeepney (CTL-1010): a Town vehicle ordered from the City, a professional license to ride it. */
    JEEPNEY,
}

/**
 * A Town vehicle ordered from the City at the Hardware Store (CTL-1010, [Player.vehicleOrder]): the [kind] and the
 * [day] ([GameDate.day]) it was ordered and paid. It arrives that night ([vehicleArrived], [NightStep.OVERNIGHT_JOBS]).
 */
@Serializable
data class VehicleOrder(val kind: VehicleKind, val day: Int)

/**
 * A vehicle as a player holds it ([Player.vehicles], CTL-1001, CTL-1002): its [kind], its [condition] 0..100 and the day
 * ([GameDate.day]) it was last [riddenOn] (null: never; wear comes the night after a ridden day). Which one the player
 * is on is [Player.riding]. A [leased] one (CTL-1004, [Player.lease]) is the owner's: it isn't counted in net worth or
 * the land tax, the player can't repair it, and its condition is back at 100 each night. A [broken] one (CTL-1005, a
 * breakdown the night after a ridden day, [vehicleBreakdowns]) can't be ridden until it is repaired. A leased one with an
 * [owner] (CTL-1013) is another player's tricycle: it wears and breaks down as the owner's own (the lessee may call the
 * mechanic) and goes back to them with its condition ([Action.EndLease]); null: Raf's, or the player's own.
 */
@Serializable
data class Vehicle(
    val kind: VehicleKind,
    val condition: Int = 100,
    val riddenOn: Int? = null,
    val leased: Boolean = false,
    val broken: Boolean = false,
    val owner: String? = null,
)

/** True for a vehicle leased from Raf (CTL-1004): he keeps it up, so it is back at 100 each night and never breaks. */
val Vehicle.fromShop: Boolean get() = leased && owner == null

/**
 * A vehicle leased from its owner (CTL-1004, D-1503; [Action.LeaseTricycle]): the [kind] and the day ([GameDate.day])
 * it was leased [since]. Raf's spare tricycle (the [owner] null): each night while leased the boundary
 * ([VehicleSpec.leasePesosPerDay], inflated, [MoneyFlow.LEASE]) is paid. A player's (CTL-1013, [owner] their id): the
 * offer's [pesos] each night, to them ([MoneyFlow.BOUNDARY]).
 */
@Serializable
data class Lease(val kind: VehicleKind, val since: Int, val owner: String? = null, val pesos: Long? = null)

/**
 * A lease ended during the day (CTL-1004, [Action.EndLease]): the [kind] and the [day] ([GameDate.day]) it was held,
 * and whether it was [ridden] that day. That night still pays the day's boundary and, when ridden, its fuel; leasing
 * again the same day (from the same owner) picks the day up again, so it is never charged twice. Cleared the night it is
 * charged. [owner] and [pesos] as [Lease]'s (CTL-1013).
 */
@Serializable
data class LeaseEnded(
    val kind: VehicleKind,
    val day: Int,
    val ridden: Boolean,
    val owner: String? = null,
    val pesos: Long? = null,
)

/**
 * One kind's numbers (CTL-1002, D-1502): its [pricePesos] (before inflation), the [minutesAcross] the village, the
 * [cargoKg] a quarry trip carries with it, the [fuelPesosPerDay] a ridden day costs (CTL-1004 charges it), whether it
 * [needsLicense] (CTL-1004), the condition lost the night after a ridden day ([wearPerDay]), a quarry trip's
 * [quarryMinutes] each way, and the [leasePesosPerDay] when it can be leased (CTL-1004), else null. CTL-1010: the
 * [townLevel] it is sold from (above [TownLevel.VILLAGE]: ordered from the City, there the next morning) and whether
 * riding it needs the [professional] license ([License.professional]). CTL-1022: whether rain on the dirt roads slows it
 * ([rainSlowed]: the kariton and the bicycle; see [rainMinutes]).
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
    val townLevel: TownLevel = TownLevel.VILLAGE,
    val professional: Boolean = false,
    val rainSlowed: Boolean = false,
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
    /** A vehicle below this condition after a ridden day rolls for a breakdown that night (CTL-1005). */
    val breakdownBelow: Int = 50,
    /**
     * The breakdown chance in per mille for each point of condition under [breakdownBelow] (CTL-1005, D-1502: 1% per 2
     * points, so 5‰ a point: 38 → 6%, 10 → 20%).
     */
    val breakdownPermillePerPoint: Int = 5,
    /** Each Labor level takes this many per mille off the breakdown chance (CTL-1005: 0.5% a level), floor 0. */
    val breakdownLaborPermillePerLevel: Int = 5,
    /** A motor vehicle's repair: the parts (CTL-1005), before inflation. */
    val motorPartsPesos: Long = 120,
    /** A motor vehicle's repair at the Hardware Store: the labour on top of the parts (CTL-1005), before inflation. */
    val motorLabourPesos: Long = 150,
    /** Calling a mechanic out ([Action.CallMechanic], CTL-1005): the call, on top of the parts, before inflation. */
    val mechanicPesos: Long = 250,
    /** The minutes waited for the mechanic, who repairs on the spot (CTL-1005); no stamina. */
    val mechanicMinutes: Int = 30,
    /** The first time a mechanic can be called (CTL-1005). */
    val mechanicOpens: Clock = Clock.at(6, 0),
    /** The mechanic's wait ends by this time (CTL-1005). */
    val mechanicCloses: Clock = Clock.at(20, 0),
    /** The condition a typhoon's landfall takes off each owned vehicle not under a carport (CTL-1005). */
    val typhoonDamage: Int = 20,
    /** The condition a super typhoon's landfall takes off each owned vehicle not under a carport (CTL-1005). */
    val superTyphoonDamage: Int = 35,
    /** The house level from which the house has a carport that covers every vehicle at home (CTL-1005: upgrade 1). */
    val carportHouseLevel: Int = 1,
    /** The professional license test's fee (CTL-1010), before inflation; paid pass or fail ([MoneyFlow.PERMITS]). */
    val proLicensePesos: Long = 800,
    /** Questions asked a professional test, out of [LicenseQuiz.PRO_QUESTIONS] (CTL-1010). */
    val proLicenseQuestions: Int = 8,
    /** Right answers that pass the professional test (CTL-1010). */
    val proLicensePassScore: Int = 7,
    /** Minutes the professional test takes (CTL-1010); no stamina. */
    val proLicenseMinutes: Int = 30,
    /** The tricycle franchise, the terminal and its passengers (CTL-1008). */
    val transport: TransportTunables = TransportTunables(),
    /** The jeepney route: its franchise, trips and riders (CTL-1011). */
    val jeepney: JeepneyTunables = JeepneyTunables(),
    /** A hired driver's wage and day (CTL-1012). */
    val driver: DriverTunables = DriverTunables(),
    /** The lowest boundary a night a player may ask for their tricycle (CTL-1013), before inflation. */
    val boundaryMinPesos: Long = 200,
    /** The highest boundary a night a player may ask for their tricycle (CTL-1013), before inflation. */
    val boundaryMaxPesos: Long = 400,
    /** The most tricycles a player may own (CTL-1013, the fleet), at home and leased out together. */
    val fleetMax: Int = 3,
    /**
     * On a wet day ([GameState.wetToday]) a [VehicleSpec.rainSlowed] ride's quarry trip and village crossing take this
     * percent of its row's minutes, rounded up (CTL-1022: the bicycle 25 → 38 and 12 → 18, the kariton 60 → 90).
     */
    val rainSlowPercent: Int = 150,
) {
    companion object {
        /**
         * The doc's rows (D-1502): the kariton ₱600, walking pace (20 min), 60 kg, wear 1, the quarry at the walk's 60
         * min; the bicycle as CTL-1001 (₱1,200, 12 min, 30 kg, wear 2, quarry 25 min); the motorcycle (CTL-1004) ₱12,000,
         * 7 min, 40 kg, ₱20 fuel a ridden day, a license, wear 3, quarry 15 min; the tricycle (CTL-1004) ₱18,000 or leased
         * ₱300 a day, 8 min, 150 kg, ₱30 fuel a ridden day, a license, wear 3, quarry 18 min. CTL-1010, from Town
         * (ordered from the City): the multicab ₱60,000, 6 min, 400 kg, ₱50 fuel, a license, wear 3, quarry 15 min; the
         * jeepney ₱120,000, 8 min, 300 kg, ₱80 fuel, the professional license, wear 3, quarry 20 min. Neither is leased.
         */
        val DEFAULT_TABLE: Map<VehicleKind, VehicleSpec> = mapOf(
            VehicleKind.KARITON to VehicleSpec(
                pricePesos = 600,
                minutesAcross = 20,
                cargoKg = 60,
                wearPerDay = 1,
                quarryMinutes = 60,
                rainSlowed = true,
            ),
            VehicleKind.BICYCLE to VehicleSpec(
                pricePesos = 1_200,
                minutesAcross = 12,
                cargoKg = 30,
                wearPerDay = 2,
                quarryMinutes = 25,
                rainSlowed = true,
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
            VehicleKind.MULTICAB to VehicleSpec(
                pricePesos = 60_000,
                minutesAcross = 6,
                cargoKg = 400,
                fuelPesosPerDay = 50,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 15,
                townLevel = TownLevel.TOWN,
            ),
            VehicleKind.JEEPNEY to VehicleSpec(
                pricePesos = 120_000,
                minutesAcross = 8,
                cargoKg = 300,
                fuelPesosPerDay = 80,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 20,
                townLevel = TownLevel.TOWN,
                professional = true,
            ),
        )

        /** The kinds sold from Town and ordered from the City (CTL-1010). */
        val TOWN_KINDS: List<VehicleKind> = listOf(VehicleKind.MULTICAB, VehicleKind.JEEPNEY)
    }
}

/** [kind]'s row, or null when it isn't sold. */
fun Tunables.vehicleSpec(kind: VehicleKind): VehicleSpec? = government.town.vehicles.table[kind]

/** A wet day (CTL-1022): rain or a storm today, the HUD's wet rule. Rain-slowed vehicles go slower on it. */
val GameState.wetToday: Boolean get() = weather == Weather.RAIN || stormToday != null

/**
 * [minutes] of [kind]'s row on a [wet] day (CTL-1022): × [VehicleTunables.rainSlowPercent] rounded up when the row is
 * [VehicleSpec.rainSlowed], else unchanged.
 */
fun Tunables.rainMinutes(kind: VehicleKind, minutes: Int, wet: Boolean): Int {
    if (!wet || vehicleSpec(kind)?.rainSlowed != true) return minutes
    val percent = government.town.vehicles.rainSlowPercent
    return (minutes * percent + 99) / 100
}

/** [kind]'s minutes across the village today (CTL-1022: rain-adjusted on a [wet] day); null for a kind not sold. */
fun Tunables.crossMinutes(kind: VehicleKind, wet: Boolean): Int? =
    vehicleSpec(kind)?.let { rainMinutes(kind, it.minutesAcross, wet) }

/** [kind]'s quarry trip minutes each way (CTL-1022: rain-adjusted on a [wet] day); null for a kind not sold. */
fun Tunables.quarryTripMinutes(kind: VehicleKind, wet: Boolean): Int? =
    vehicleSpec(kind)?.let { rainMinutes(kind, it.quarryMinutes, wet) }

/** [kind]'s price before inflation (0 for a kind not sold). */
fun Tunables.vehiclePrice(kind: VehicleKind): Long = vehicleSpec(kind)?.pricePesos ?: 0L

/** [kind]'s price today, after inflation. */
fun GameState.vehiclePrice(kind: VehicleKind): Long = inflated(tunables.vehiclePrice(kind))

/** True for a motor vehicle (CTL-1005): one whose row burns fuel ([VehicleSpec.fuelPesosPerDay] above 0). */
fun Tunables.isMotor(kind: VehicleKind): Boolean = (vehicleSpec(kind)?.fuelPesosPerDay ?: 0L) > 0L

/**
 * The parts for repairing [kind], before inflation (CTL-1005): a motor vehicle's [VehicleTunables.motorPartsPesos], else
 * [VehicleTunables.repairPercent] of the price (rounded half up), the bicycle's and the kariton's whole repair.
 */
fun Tunables.vehiclePartsPesos(kind: VehicleKind): Long {
    val numbers = government.town.vehicles
    return if (isMotor(kind)) numbers.motorPartsPesos else roundDiv(vehiclePrice(kind) * numbers.repairPercent, 100)
}

/**
 * Repairing [kind] at the Hardware Store today, after inflation: the bicycle and the kariton [VehicleTunables.repairPercent]
 * of the price (rounded half up); a motor vehicle the parts and the labour (CTL-1005: ₱120 + ₱150).
 */
fun GameState.vehicleRepairPrice(kind: VehicleKind): Long {
    val labour = if (tunables.isMotor(kind)) tunables.government.town.vehicles.motorLabourPesos else 0L
    return inflated(tunables.vehiclePartsPesos(kind) + labour)
}

/** Calling a mechanic out for [kind] today (CTL-1005), after inflation: [VehicleTunables.mechanicPesos] and the parts. */
fun GameState.mechanicPrice(kind: VehicleKind): Long =
    inflated(tunables.government.town.vehicles.mechanicPesos + tunables.vehiclePartsPesos(kind))

/** True when [vehicle] is worn: below [VehicleTunables.wornBelow]. */
fun Tunables.vehicleWorn(vehicle: Vehicle): Boolean = vehicle.condition < government.town.vehicles.wornBelow

/** The vehicle the player is on right now, or null on foot. */
val Player.ridden: Vehicle? get() = riding?.let { vehicles[it] }

/** True while the player is on one of their vehicles. */
val Player.isRiding: Boolean get() = ridden != null

/** What [kind] counts for in net worth and the property value (uninflated): [VehicleTunables.valuePercent] of its price. */
internal fun Tunables.vehicleValue(kind: VehicleKind): Long =
    vehiclePrice(kind) * government.town.vehicles.valuePercent / 100

/**
 * What all of [player]'s own vehicles count for in net worth and the property value (uninflated); a leased one 0. A
 * vehicle ordered from the City and paid (CTL-1010, [Player.vehicleOrder]) counts already. CTL-1013: the spare tricycles
 * ([Player.fleet]) and those leased out to other players ([Player.leasedOut]) count for their owner, never the lessee.
 */
internal fun Tunables.vehiclesValue(player: Player): Long =
    player.vehicles.values.filterNot { it.leased }.sumOf { vehicleValue(it.kind) } +
        player.fleet.sumOf { vehicleValue(it.kind) } +
        player.leasedOut.sumOf { vehicleValue(it.kind) } +
        (player.vehicleOrder?.let { vehicleValue(it.kind) } ?: 0L)

/** True when [kind] is ordered from the City (CTL-1010): its row is sold from above [TownLevel.VILLAGE]. */
fun Tunables.orderedFromCity(kind: VehicleKind): Boolean =
    (vehicleSpec(kind)?.townLevel ?: TownLevel.VILLAGE) > TownLevel.VILLAGE

/**
 * [Rejection.NeedsLicense] when riding [kind] needs a driver's license (CTL-1004) and [player] has none, or needs the
 * professional license (CTL-1010, the jeepney) and [player]'s license isn't [License.professional]; else null.
 */
internal fun Tunables.licenseRefusal(player: Player, kind: VehicleKind): Rejection? {
    val spec = vehicleSpec(kind) ?: return null
    val missing = (spec.needsLicense && player.license == null) ||
        (spec.professional && player.license?.professional != true)
    return Rejection.NeedsLicense(kind).takeIf { missing }
}

/**
 * Why [Action.BuyVehicle] of [kind] would be refused for [playerId], or null: [Rejection.NotSold] (no row),
 * [Rejection.NotTown] for a Town vehicle below its level (CTL-1010), the Hardware Store closed, [Rejection.Leasing],
 * [Rejection.AlreadyOwnsVehicle] (one of each kind), [Rejection.VehicleOrdered] while an order from the City waits
 * (CTL-1010: one at a time, for a Town vehicle), not enough cash. CTL-1013: a tricycle may be bought again up to
 * [VehicleTunables.fleetMax] owned ([tricyclesOwned]), else [Rejection.FleetFull].
 */
fun GameState.buyVehicleRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    val spec = tunables.vehicleSpec(kind) ?: return Rejection.NotSold(kind)
    val price = vehiclePrice(kind)
    val order = player.vehicleOrder
    val fleetMax = tunables.government.town.vehicles.fleetMax
    return when {
        townLevel < spec.townLevel -> Rejection.NotTown

        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed

        player.vehicles[kind]?.leased == true -> Rejection.Leasing(kind)

        kind == VehicleKind.TRICYCLE && player.tricyclesOwned >= fleetMax ->
            if (fleetMax <= 1) Rejection.AlreadyOwnsVehicle(kind) else Rejection.FleetFull(fleetMax)

        kind != VehicleKind.TRICYCLE && kind in player.vehicles -> Rejection.AlreadyOwnsVehicle(kind)

        order != null && (order.kind == kind || tunables.orderedFromCity(kind)) -> Rejection.VehicleOrdered(order.kind)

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

        player.repairTarget(kind) == null -> Rejection.NotWorn

        else -> vehicleRepairPrice(kind).let {
            if (player.cash < it) Rejection.NotEnoughCash(needed = it, available = player.cash) else null
        }
    }
}

/**
 * [Action.BuyVehicle]: the price ([MoneyFlow.VEHICLES]) and an errand at the Hardware Store; a fresh vehicle. A Town
 * vehicle (CTL-1010, [orderedFromCity]) is paid now and ordered from the City: [Player.vehicleOrder], there the next
 * morning ([vehicleArrived]). A tricycle bought while one is at hand joins the fleet ([Player.fleet], CTL-1013).
 */
internal fun GameState.buyVehicle(actor: String, kind: VehicleKind): Outcome {
    buyVehicleRefusal(actor, kind)?.let { return reject(it) }
    val price = vehiclePrice(kind)
    val ordered = tunables.orderedFromCity(kind)
    val today = date.day
    return spend(tunables.errandCost, actor) {
        val paid = it.copy(cash = it.cash - price).flow(MoneyFlow.VEHICLES, -price)
        if (ordered) {
            paid.copy(vehicleOrder = VehicleOrder(kind, today))
        } else if (kind in paid.vehicles) {
            paid.copy(fleet = paid.fleet + Vehicle(kind))
        } else {
            paid.copy(vehicles = paid.vehicles + (kind to Vehicle(kind)))
        }
    }
}

/**
 * The night a vehicle ordered from the City arrives (CTL-1010; [NightStep.OVERNIGHT_JOBS]): [Player.vehicleOrder]'s kind
 * joins [Player.vehicles] fresh and the order clears. Gives the player and the kind that arrived, or null.
 */
internal fun Player.vehicleArrived(): Pair<Player, VehicleKind?> {
    val order = vehicleOrder ?: return this to null
    return copy(vehicles = vehicles + (order.kind to Vehicle(order.kind)), vehicleOrder = null) to order.kind
}

/**
 * Which of [kind] a repair is for (CTL-1013): -1 for the one in [Player.vehicles] when worn or broken, else the index of
 * the first spare in [Player.fleet] that is; null when none needs it.
 */
internal fun Player.repairTarget(kind: VehicleKind): Int? {
    fun Vehicle.needsRepair() = condition < 100 || broken
    if (vehicles[kind]?.needsRepair() == true) return -1
    return fleet.indexOfFirst { it.kind == kind && it.needsRepair() }.takeIf { it >= 0 }
}

/**
 * [Action.RepairVehicle]: [kind] back to 100 and not broken for [vehicleRepairPrice] ([MoneyFlow.REPAIRS]), an errand.
 * The one ridden first, else a spare tricycle at home (CTL-1013, [repairTarget]).
 */
internal fun GameState.repairVehicle(actor: String, kind: VehicleKind): Outcome {
    repairVehicleRefusal(actor, kind)?.let { return reject(it) }
    val target = player(actor).repairTarget(kind) ?: return reject(Rejection.NotWorn)
    val price = vehicleRepairPrice(kind)
    return spend(tunables.errandCost, actor) {
        val repaired = if (target < 0) {
            it.copy(vehicles = it.vehicles + (kind to it.vehicles.getValue(kind).copy(condition = 100, broken = false)))
        } else {
            it.copy(
                fleet = it.fleet.mapIndexed { i, v ->
                    if (i ==
                        target
                    ) {
                        v.copy(condition = 100, broken = false)
                    } else {
                        v
                    }
                },
            )
        }
        repaired.copy(cash = it.cash - price).flow(MoneyFlow.REPAIRS, -price)
    }
}

/** True while [clock] plus the mechanic's wait lies in the mechanic's hours (CTL-1005: 06:00 to 20:00). */
fun Tunables.mechanicOpen(clock: Clock): Boolean {
    val numbers = government.town.vehicles
    return clock >= numbers.mechanicOpens && clock.minutes + numbers.mechanicMinutes <= numbers.mechanicCloses.minutes
}

/**
 * Why [Action.CallMechanic] for [kind] would be refused for [playerId], or null (CTL-1005): [Rejection.NoVehicle],
 * [Rejection.LeasedVehicle] (Raf's; one leased from a player may have the mechanic, CTL-1013), [Rejection.NotBroken] (the mechanic comes out for a breakdown only), [Rejection.InCave]
 * (outdoors only; the screen keeps it to outdoor maps), [Rejection.MechanicClosed] outside 06:00 to 20:00, not enough
 * cash ([mechanicPrice]); [Rejection.TooLate] comes from the wait itself.
 */
fun GameState.mechanicRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val player = player(playerId)
    val vehicle = player.vehicles[kind]
    return when {
        vehicle == null -> Rejection.NoVehicle

        vehicle.fromShop -> Rejection.LeasedVehicle

        !vehicle.broken -> Rejection.NotBroken(kind)

        player.mining.floor != null -> Rejection.InCave

        !tunables.mechanicOpen(player.clock) -> Rejection.MechanicClosed(
            opens = tunables.government.town.vehicles.mechanicOpens,
            closes = tunables.government.town.vehicles.mechanicCloses,
        )

        else -> mechanicPrice(kind).let {
            if (player.cash < it) Rejection.NotEnoughCash(needed = it, available = player.cash) else null
        }
    }
}

/**
 * [Action.CallMechanic]: a mechanic comes to the player and repairs [kind] on the spot (CTL-1005): [mechanicPrice]
 * ([MoneyFlow.REPAIRS]), [VehicleTunables.mechanicMinutes] waited, no stamina; condition 100, not broken.
 */
internal fun GameState.callMechanic(actor: String, kind: VehicleKind): Outcome {
    mechanicRefusal(actor, kind)?.let { return reject(it) }
    val vehicle = player(actor).vehicles.getValue(kind)
    val price = mechanicPrice(kind)
    val wait = Cost(minutes = tunables.government.town.vehicles.mechanicMinutes, stamina = 0)
    return spend(wait, actor, active = false) {
        it.copy(
            cash = it.cash - price,
            vehicles = it.vehicles + (kind to vehicle.copy(condition = 100, broken = false)),
        )
            .flow(MoneyFlow.REPAIRS, -price)
    }
}

/**
 * [Action.RideVehicle]: on [kind] (switching from another), or off with null; no clock or stamina. Getting on marks
 * today ridden ([Vehicle.riddenOn]); [Rejection.NoVehicle] for a kind the player doesn't own, or getting off on foot;
 * [Rejection.NeedsLicense] for a motor vehicle without a driver's license (CTL-1004); [Rejection.WithDriver] while
 * it is out with the player's hired driver (CTL-1012); [Rejection.LeasedOut] while the player's only tricycle is leased
 * to another player (CTL-1013).
 */
internal fun GameState.rideVehicle(actor: String, kind: VehicleKind?): Outcome {
    val player = player(actor)
    if (kind == null) {
        if (player.riding == null) return reject(Rejection.NoVehicle)
        return Outcome(updatePlayer(actor) { it.copy(riding = null) })
    }
    val vehicle = player.vehicles[kind] ?: return reject(player.missingVehicle(kind))
    withDriverRefusal(player, kind)?.let { return reject(it) }
    tunables.licenseRefusal(player, kind)?.let { return reject(it) }
    if (vehicle.broken) return reject(Rejection.Broken(kind))
    return Outcome(
        updatePlayer(actor) {
            it.copy(riding = kind, vehicles = it.vehicles + (kind to vehicle.copy(riddenOn = date.day)))
        },
    )
}

/**
 * A quarry trip's way ([Action.GoToQuarry], [Action.LeaveQuarry]) by [kind]: the minutes (its row's
 * [VehicleSpec.quarryMinutes], × [VehicleTunables.rainSlowPercent] for a rain-slowed one on a wet day (CTL-1022), or
 * walking pace when it is worn; × [GrowingPainsTunables.trafficPercent] for a motor vehicle in traffic, CTL-1025); or
 * [Rejection.NoVehicle] without that kind, or
 * [Rejection.NeedsLicense] for a motor vehicle without a driver's license (CTL-1004), or [Rejection.Broken] for a
 * broken-down one (CTL-1005).
 */
internal fun GameState.tripBy(player: Player, kind: VehicleKind): Pair<Int, Rejection?> {
    val vehicle = player.vehicles[kind]
    val spec = tunables.vehicleSpec(kind)
    if (vehicle == null || spec == null) return 0 to player.missingVehicle(kind)
    withDriverRefusal(player, kind)?.let { return 0 to it }
    tunables.licenseRefusal(player, kind)?.let { return 0 to it }
    if (vehicle.broken) return 0 to Rejection.Broken(kind)
    val minutes = if (tunables.vehicleWorn(vehicle)) {
        tunables.mining.walkMinutes
    } else {
        // Traffic (CTL-1025) slows a motor vehicle; rain slows a bicycle or a kariton (CTL-1022).
        val minutes = tunables.rainMinutes(kind, spec.quarryMinutes, wetToday)
        if (tunables.isMotor(kind)) trafficMinutes(minutes) else minutes
    }
    return minutes to null
}

/** [Player] with [kind] marked ridden today, for a trip by vehicle (what the player is riding unchanged). */
internal fun Player.markedRidden(kind: VehicleKind, day: Int): Player =
    vehicles[kind]?.let { copy(vehicles = vehicles + (kind to it.copy(riddenOn = day))) } ?: this

/** The kg a quarry trip by [kind] carries: its row's [VehicleSpec.cargoKg] (null: no row). */
internal fun Tunables.tripCargoKg(kind: VehicleKind): Int? = vehicleSpec(kind)?.cargoKg

/**
 * The night's wear (CTL-1001, CTL-1002; run in [NightStep.OVERNIGHT_JOBS]): each vehicle ridden today
 * ([Vehicle.riddenOn] is [day]) loses its row's [VehicleSpec.wearPerDay] condition, never below 0, but one leased from
 * Raf is back at 100 (he keeps it up, CTL-1004; one leased from a player wears as the owner's, CTL-1013); spares at home
 * ([Player.fleet]) wear the same; and every night the player gets off ([Player.riding] null).
 */
internal fun Player.vehicleOvernight(day: Int, t: Tunables): Player {
    if (vehicles.isEmpty() && fleet.isEmpty() && riding == null) return this
    fun Vehicle.worn(): Vehicle {
        val wear = if (riddenOn == day) t.vehicleSpec(kind)?.wearPerDay ?: 0 else 0
        return copy(condition = if (fromShop) 100 else (condition - wear).coerceAtLeast(0))
    }
    return copy(vehicles = vehicles.mapValues { it.value.worn() }, fleet = fleet.map { it.worn() }, riding = null)
}

/**
 * The breakdown chance in per mille for a vehicle at [condition] ridden by [player] (CTL-1005, D-1502): 0 at
 * [VehicleTunables.breakdownBelow] and up, else [VehicleTunables.breakdownPermillePerPoint] for each point under it, less
 * [VehicleTunables.breakdownLaborPermillePerLevel] for each Labor level past 1 (a new player has the doc's curve), never
 * below 0.
 */
fun Tunables.breakdownPermille(player: Player, condition: Int): Int {
    val numbers = government.town.vehicles
    val under = numbers.breakdownBelow - condition
    if (under <= 0) return 0
    val labor = (player.level(Skill.LABOR) - 1) * numbers.breakdownLaborPermillePerLevel
    return (under * numbers.breakdownPermillePerPoint - labor).coerceAtLeast(0)
}

/** A breakdown roll's own stream (CTL-1005): the world seed, the night's [day], the player and the vehicle's kind. */
internal fun GameState.breakdownSeed(day: Int, playerId: String, kind: VehicleKind): Int = mix(
    mix(mix(mix(worldSeed, BREAKDOWN_STREAM), day), playerId.fold(BREAKDOWN_STREAM) { h, c -> h * 31 + c.code }),
    kind.ordinal,
)

private const val BREAKDOWN_STREAM = 0x0B2E_A4D0

/**
 * The night's breakdowns (CTL-1005; [NightStep.OVERNIGHT_JOBS], after [vehicleOvernight]'s wear): each vehicle of
 * [player] ridden on [day], not leased from Raf and not broken already, rolls 0..999 from [breakdownSeed] against
 * [breakdownPermille] at its condition after the wear; below it breaks down ([Vehicle.broken]). Rolled at night so the
 * day's riding is never cut short. CTL-1013: one leased from a player rolls as the owner's would (with the lessee's
 * Labor), and so does a spare at home ridden today (one back from a lease), on a stream of its own. Gives the player
 * and the vehicles that broke tonight (kind and condition).
 */
internal fun GameState.vehicleBreakdowns(player: Player, day: Int): Pair<Player, List<Vehicle>> {
    fun Vehicle.breaks(seed: Int): Boolean {
        if (riddenOn != day || fromShop || broken) return false
        val chance = tunables.breakdownPermille(player, condition)
        return chance > 0 && SeededRandom(seed).nextInt(0, 1_000) < chance
    }
    val broke = player.vehicles.values.filter { it.breaks(breakdownSeed(day, player.id, it.kind)) }.map { it.kind }
    val spares = player.fleet.indices.filter { i ->
        val v = player.fleet[i]
        v.breaks(mix(breakdownSeed(day, player.id, v.kind), i + 1))
    }
    if (broke.isEmpty() && spares.isEmpty()) return player to emptyList()
    val vehicles = player.vehicles + broke.associateWith { player.vehicles.getValue(it).copy(broken = true) }
    val fleet = player.fleet.mapIndexed { i, v -> if (i in spares) v.copy(broken = true) else v }
    return player.copy(vehicles = vehicles, fleet = fleet) to
        (broke.map { vehicles.getValue(it) } + spares.map { fleet[it] })
}

/** True when [player]'s house has a carport that covers their vehicles from storms (CTL-1005: house upgrade 1). */
fun Tunables.hasCarport(player: Player): Boolean = player.houseLevel >= government.town.vehicles.carportHouseLevel

/**
 * The condition [player]'s vehicles lose to [storm]'s landfall (CTL-1005): each vehicle at home but Raf's leased one
 * (CTL-1013: one leased from a player is hit as the owner's, under the lessee's roof; spares in [Player.fleet] are hit
 * too, by [withStormDamage], though not listed here) loses
 * [VehicleTunables.typhoonDamage] in a typhoon or [VehicleTunables.superTyphoonDamage] in a super typhoon, never below
 * 0, unless the house has a carport ([hasCarport]). A vehicle is never lost. Kind -> condition lost; empty when none.
 */
fun Tunables.vehicleStormDamage(player: Player, storm: Storm): Map<VehicleKind, Int> {
    val damage = stormDamagePoints(player, storm)
    if (damage <= 0) return emptyMap()
    return player.vehicles.values.filterNot { it.fromShop }
        .associate { it.kind to minOf(damage, it.condition) }
        .filterValues { it > 0 }
}

/** The condition [storm] takes off each of [player]'s vehicles at home: 0 without a typhoon or under a carport. */
private fun Tunables.stormDamagePoints(player: Player, storm: Storm): Int {
    val numbers = government.town.vehicles
    val damage = when (storm.strength) {
        StormStrength.TYPHOON -> numbers.typhoonDamage
        StormStrength.SUPER_TYPHOON -> numbers.superTyphoonDamage
        else -> 0
    }
    return if (damage <= 0 || hasCarport(player)) 0 else damage
}

/** [player] after [storm]'s landfall on their vehicles ([vehicleStormDamage]) and spare tricycles (CTL-1013). */
internal fun Tunables.withStormDamage(player: Player, storm: Storm): Player {
    val damage = vehicleStormDamage(player, storm)
    val spareDamage = stormDamagePoints(player, storm)
    if (damage.isEmpty() && (spareDamage == 0 || player.fleet.isEmpty())) return player
    return player.copy(
        vehicles = player.vehicles.mapValues { (kind, v) -> v.copy(condition = v.condition - (damage[kind] ?: 0)) },
        fleet = player.fleet.map { it.copy(condition = (it.condition - spareDamage).coerceAtLeast(0)) },
    )
}

/** True when a typhoon or a super typhoon lands with [storm] (CTL-1005: the eve's VEHICLE_STORM notice). */
internal fun Storm.harmsVehicles(): Boolean =
    strength == StormStrength.TYPHOON || strength == StormStrength.SUPER_TYPHOON

/**
 * Why [Action.LeaseTricycle] would be refused for [playerId], or null (CTL-1004): the Hardware Store closed,
 * [Rejection.Leasing] while one is leased, [Rejection.AlreadyOwnsVehicle] when the player owns a tricycle (CTL-1013: at
 * hand, spare or leased out), [Rejection.NotSold] when the table has no tricycle row with a lease price. Nothing is paid
 * now: the boundary is paid each night. CTL-1013: [fromPlayer] takes that player's offer, [Rejection.OfferGone] when it
 * is gone, is the player's own, or the owner has no tricycle free to hand over ([tricycleToLeaseOut]).
 */
fun GameState.leaseRefusal(playerId: String, fromPlayer: String? = null): Rejection? {
    val player = player(playerId)
    val kind = VehicleKind.TRICYCLE
    val offer = fromPlayer?.let { from -> leaseOffers.firstOrNull { it.owner == from && it.kind == kind } }
    return when {
        fromPlayer == null && tunables.vehicleSpec(kind)?.leasePesosPerDay == null -> Rejection.NotSold(kind)
        !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed
        player.lease != null -> Rejection.Leasing(player.lease.kind)
        kind in player.vehicles || player.tricyclesOwned > 0 -> Rejection.AlreadyOwnsVehicle(kind)
        fromPlayer == null -> null
        offer == null || fromPlayer == playerId -> Rejection.OfferGone
        players.none { it.id == fromPlayer } -> Rejection.OfferGone
        player(fromPlayer).tricycleToLeaseOut(date.day) == null -> Rejection.OfferGone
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
 * lease ended today on a ridden day ([Player.leaseEnded]) unless the vehicle of that kind now held was ridden today too
 * (the same day picked up again).
 */
internal fun GameState.fuelTonight(player: Player): Long {
    val ridden = player.vehicles.values.filter { it.riddenOn == date.day }.sumOf { fuelPrice(it.kind) }
    val ended = endedToday(player)
        ?.takeIf { it.ridden && player.vehicles[it.kind]?.riddenOn != date.day }
        ?.let { fuelPrice(it.kind) }
    return ridden + (ended ?: 0L)
}

/** One night's boundary a lessee owes (CTL-1004, CTL-1013): to [owner] (null: Raf), [pesos]. */
internal data class LeaseCharge(val owner: String?, val pesos: Long)

/**
 * Tonight's boundaries [player] owes: for the lease held ([Player.lease]) and for one ended today ([Player.leaseEnded])
 * (CTL-1004); each once. Raf's at [leasePrice], a player's at the offer's pesos (CTL-1013).
 */
internal fun GameState.leaseChargesTonight(player: Player): List<LeaseCharge> = listOfNotNull(
    player.lease?.let { LeaseCharge(it.owner, it.pesos ?: leasePrice(it.kind)) },
    endedToday(player)?.let { LeaseCharge(it.owner, it.pesos ?: leasePrice(it.kind)) },
)

/** Tonight's boundary to Raf for [player]'s lease ([leasePrice], [MoneyFlow.LEASE], CTL-1004); 0 without one. */
internal fun GameState.leaseTonight(player: Player): Long =
    leaseChargesTonight(player).filter { it.owner == null }.sumOf { it.pesos }

/** [Action.LeaseTricycle]: a leased tricycle in [Player.vehicles] and [Player.lease], an errand at the Hardware Store. */
internal fun GameState.leaseTricycle(actor: String, fromPlayer: String? = null): Outcome {
    leaseRefusal(actor, fromPlayer)?.let { return reject(it) }
    val kind = VehicleKind.TRICYCLE
    val today = date.day
    val offer = fromPlayer?.let { from -> leaseOffers.first { it.owner == from && it.kind == kind } }
    val handed = fromPlayer?.let { player(it).tricycleToLeaseOut(today) }
    // Leased again the day a lease ended, from the same owner: the same day, charged once (its fuel once too).
    val ended = player(actor).leaseEnded?.takeIf { it.day == today && it.kind == kind && it.owner == fromPlayer }
    val riddenOn = today.takeIf { ended?.ridden == true } ?: handed?.riddenOn
    val vehicle = handed?.copy(riddenOn = riddenOn, leased = true, owner = fromPlayer)
        ?: Vehicle(kind, riddenOn = riddenOn, leased = true)
    val leased = spend(tunables.errandCost, actor) {
        it.copy(
            vehicles = it.vehicles + (kind to vehicle),
            lease = Lease(kind, since = today, owner = fromPlayer, pesos = offer?.pesos),
            leaseEnded = it.leaseEnded.takeIf { ended == null },
        )
    }
    if (leased.rejection != null || fromPlayer == null || offer == null) return leased
    return leased.copy(state = leased.state.withLeasedOut(fromPlayer, actor, offer))
}

/**
 * [Action.EndLease]: the leased vehicle goes back to its owner (off it first when riding it); no clock. Today is still
 * paid tonight: the boundary, and the fuel when it was ridden ([Player.leaseEnded]). [Rejection.NotLeasing] without a
 * lease. CTL-1013: a player's tricycle is back with its owner the next morning ([LeasedOutTricycle.returned]), with its
 * condition.
 */
internal fun GameState.endLease(actor: String): Outcome {
    val lease = player(actor).lease ?: return reject(Rejection.NotLeasing)
    val today = date.day
    val held = player(actor).vehicles[lease.kind]
    val ended = updatePlayer(actor) {
        it.copy(
            vehicles = it.vehicles - lease.kind,
            lease = null,
            leaseEnded = LeaseEnded(
                lease.kind,
                today,
                ridden = held?.riddenOn == today,
                owner = lease.owner,
                pesos = lease.pesos,
            ),
            riding = it.riding.takeUnless { r -> r == lease.kind },
        )
    }
    val owner = lease.owner ?: return Outcome(ended)
    return Outcome(ended.withReturned(owner, actor, held))
}
