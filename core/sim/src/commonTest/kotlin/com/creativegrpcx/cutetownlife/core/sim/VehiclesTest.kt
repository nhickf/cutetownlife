package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * CTL-1001: the bicycle, bought and repaired at the Hardware Store, ridden to the quarry, worn by the days it is ridden.
 * CTL-1002: one of each kind a player, ridden one at a time; the bicycle is a row of the vehicle table.
 */
class VehiclesTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun GameState.withBike(condition: Int = 100, riddenOn: Int? = null, riding: Boolean = false) = withPlayer {
        it.copy(
            vehicles = it.vehicles + (VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE, condition, riddenOn)),
            riding = if (riding) VehicleKind.BICYCLE else it.riding,
        )
    }

    private val Player.bike: Vehicle? get() = vehicles[VehicleKind.BICYCLE]

    private val shopping = GameState.newFarmer(seed = 1).withPlayer { it.copy(clock = Clock.at(9, 0), cash = 10_000) }

    /** A worker with the pass, the road built and a bicycle, in the village at 06:00. */
    private val rider = GameState.newWorker(seed = 1).let { it.copy(projects = it.projects + TownProject.QUARRY_ROAD) }
        .withPlayer {
            it.copy(clock = Clock.at(6, 0), stamina = 500, cash = 10_000, mining = it.mining.copy(pass = true))
        }
        .withBike()

    @Test
    fun aBicycleIsBoughtAtTheHardwareStoreForTwelveHundredPesos() {
        val bought = shopping.act(Action.BuyVehicle(VehicleKind.BICYCLE))
        assertEquals(mapOf(VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE)), bought.player.vehicles)
        assertEquals(10_000 - 1_200L, bought.player.cash)
        assertEquals(-1_200, bought.player.flowsToday[MoneyFlow.VEHICLES])
        assertEquals(shopping.player.clock + shopping.tunables.errandCost.minutes, bought.player.clock)
        assertEquals(shopping.player.stamina, bought.player.stamina)
        assertEquals(FlowClass.SINK, MoneyFlow.VEHICLES.flowClass)
    }

    @Test
    fun buyingIsRefusedClosedOwnedOrBroke() {
        val buy = Action.BuyVehicle(VehicleKind.BICYCLE)
        assertEquals(
            Rejection.HardwareStoreClosed,
            shopping.withPlayer {
                it.copy(clock = Clock.at(7, 0))
            }.refused(buy),
        )
        val owned = shopping.act(buy)
        assertEquals(Rejection.AlreadyOwnsVehicle(VehicleKind.BICYCLE), owned.refused(buy))
        assertEquals(
            Rejection.NotEnoughCash(needed = 1_200, available = 1_199),
            shopping.withPlayer { it.copy(cash = 1_199) }.refused(buy),
        )
        assertEquals(owned.buyVehicleRefusal("p1", VehicleKind.BICYCLE), owned.refused(buy))
    }

    @Test
    fun priceAndRepairInflate() {
        assertEquals(1_200L, shopping.vehiclePrice(VehicleKind.BICYCLE))
        assertEquals(120L, shopping.vehicleRepairPrice(VehicleKind.BICYCLE))
        val dearer = shopping.copy(priceIndexPermille = 1_100)
        assertEquals(1_320L, dearer.vehiclePrice(VehicleKind.BICYCLE))
        assertEquals(132L, dearer.vehicleRepairPrice(VehicleKind.BICYCLE))
    }

    @Test
    fun ridingNeedsAVehicleCostsNothingAndMarksTheDay() {
        assertEquals(Rejection.NoVehicle, shopping.refused(Action.RideVehicle(VehicleKind.BICYCLE)))
        assertEquals(Rejection.NoVehicle, shopping.refused(Action.RideVehicle(null)))
        val bike = shopping.withBike()
        val on = bike.act(Action.RideVehicle(VehicleKind.BICYCLE))
        assertEquals(VehicleKind.BICYCLE, on.player.riding)
        assertTrue(on.player.isRiding)
        assertEquals(on.date.day, on.player.bike?.riddenOn)
        assertEquals(bike.player.clock, on.player.clock)
        assertEquals(bike.player.stamina, on.player.stamina)
        val off = on.act(Action.RideVehicle(null))
        assertNull(off.player.riding)
        assertEquals(on.date.day, off.player.bike?.riddenOn)
    }

    @Test
    fun aBicycleWearsOnlyTheNightAfterARiddenDayAndNeverBelowZero() {
        val ridden = shopping.withBike().act(Action.RideVehicle(VehicleKind.BICYCLE)).act(Action.Sleep)
        assertEquals(98, ridden.player.bike?.condition)
        assertNull(ridden.player.riding)
        val rested = ridden.act(Action.Sleep) // not ridden that day
        assertEquals(98, rested.player.bike?.condition)
        val worn = shopping.withBike(condition = 1).act(Action.RideVehicle(VehicleKind.BICYCLE)).act(Action.Sleep)
        assertEquals(0, worn.player.bike?.condition)
    }

    @Test
    fun aRepairBringsItBackToHundredForAFlowOfRepairs() {
        val worn = shopping.withBike(condition = 40)
        val fixed = worn.act(Action.RepairVehicle(VehicleKind.BICYCLE))
        assertEquals(100, fixed.player.bike?.condition)
        assertEquals(10_000 - 120L, fixed.player.cash)
        assertEquals(-120, fixed.player.flowsToday[MoneyFlow.REPAIRS])
        assertEquals(Rejection.NotWorn, fixed.refused(Action.RepairVehicle(VehicleKind.BICYCLE)))
        assertEquals(Rejection.NoVehicle, shopping.refused(Action.RepairVehicle(VehicleKind.BICYCLE)))
        assertEquals(
            Rejection.HardwareStoreClosed,
            worn.withPlayer { it.copy(clock = Clock.at(7, 0)) }.refused(Action.RepairVehicle(VehicleKind.BICYCLE)),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 120, available = 119),
            worn.withPlayer { it.copy(cash = 119) }.refused(Action.RepairVehicle(VehicleKind.BICYCLE)),
        )
    }

    @Test
    fun aVehicleCountsHalfItsPriceInNetWorthAndTheProperty() {
        val without = shopping
        val with = shopping.withBike()
        assertEquals(600L, with.netWorth("p1") - without.netWorth("p1"))
        assertEquals(600L, with.propertyValue(with.player) - without.propertyValue(without.player))
        assertTrue(with.landTax(with.player) > without.landTax(without.player))
        val dearer = with.copy(priceIndexPermille = 1_100)
        val bikeless = dearer.withBikeless()
        assertEquals(660L, dearer.propertyValue(dearer.player) - bikeless.propertyValue(bikeless.player))
    }

    private fun GameState.withBikeless() = withPlayer { it.copy(vehicles = emptyMap(), riding = null) }

    @Test
    fun theQuarryByBicycleTakesTwentyFiveMinutesEachWayAndCostsNoFare() {
        val by = VehicleKind.BICYCLE
        val there = rider.act(Action.GoToQuarry(by = by))
        assertTrue(there.player.mining.atQuarry)
        assertEquals(rider.player.clock + 25, there.player.clock)
        assertNull(there.player.flowsToday[MoneyFlow.FARES])
        assertEquals(rider.player.cash, there.player.cash)
        assertEquals(there.date.day, there.player.bike?.riddenOn)
        val back = there.act(Action.LeaveQuarry(by = by))
        assertFalse(back.player.mining.atQuarry)
        assertEquals(there.player.clock + 25, back.player.clock)
        assertNull(back.player.flowsToday[MoneyFlow.FARES])
        // By wins over walk.
        assertEquals(rider.player.clock + 25, rider.act(Action.GoToQuarry(walk = true, by = by)).player.clock)
    }

    @Test
    fun aWornBicycleGoesAtWalkingPace() {
        val worn = rider.withBike(condition = 49)
        val there = worn.act(Action.GoToQuarry(by = VehicleKind.BICYCLE))
        assertEquals(worn.player.clock + 60, there.player.clock)
        assertEquals(worn.player.clock + 60 + 60, there.act(Action.LeaveQuarry(by = VehicleKind.BICYCLE)).player.clock)
        val fine = rider.withBike(condition = 50)
        assertEquals(fine.player.clock + 25, fine.act(Action.GoToQuarry(by = VehicleKind.BICYCLE)).player.clock)
    }

    @Test
    fun theQuarryByBicycleNeedsABicycle() {
        val bikeless = rider.withBikeless()
        assertEquals(Rejection.NoVehicle, bikeless.refused(Action.GoToQuarry(by = VehicleKind.BICYCLE)))
        val there = rider.act(Action.GoToQuarry())
        assertEquals(Rejection.NoVehicle, there.withBikeless().refused(Action.LeaveQuarry(by = VehicleKind.BICYCLE)))
    }

    @Test
    fun aVehicleSurvivesASaveAndAVersion69SaveHasDefaultVehicleTunables() {
        val played = shopping.withBike(condition = 80, riddenOn = 1, riding = true)
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(87, SaveCodec.CURRENT_VERSION)
        val root = Json.parseToJsonElement(SaveCodec.encode(shopping)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                val p = it.jsonObject
                val mining = JsonObject(p.getValue("mining").jsonObject - "tripCargoKg")
                JsonObject(p - "vehicles" - "riding" + ("vehicle" to JsonNull) + ("mining" to mining))
            },
        )
        val old = JsonObject(
            state + ("players" to players) + (
                "tunables" to JsonObject(
                    tunables + ("government" to JsonObject(government + ("town" to JsonObject(town - "vehicles")))),
                )
                ),
        )
        val v69 = JsonObject(root + ("version" to JsonPrimitive(69)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v69.toString()))
        assertEquals(69, loaded.fromVersion)
        assertEquals(VehicleTunables(), loaded.state.tunables.government.town.vehicles)
        assertEquals(emptyMap(), loaded.state.player.vehicles)
        assertNull(loaded.state.player.riding)
    }

    // CTL-1002: the vehicle table, more than one vehicle, and the kariton.

    @Test
    fun theTableHasTheKaritonAndTheBicycleWithoutFuelOrLicense() {
        val table = VehicleTunables().table
        assertEquals(
            VehicleSpec(
                pricePesos = 600,
                minutesAcross = 20,
                cargoKg = 60,
                wearPerDay = 1,
                quarryMinutes = 60,
                rainSlowed = true,
            ),
            table[VehicleKind.KARITON],
        )
        assertEquals(
            VehicleSpec(
                pricePesos = 1_200,
                minutesAcross = 12,
                cargoKg = 30,
                wearPerDay = 2,
                quarryMinutes = 25,
                rainSlowed = true,
            ),
            table[VehicleKind.BICYCLE],
        )
        listOf(VehicleKind.KARITON, VehicleKind.BICYCLE).map(table::getValue).forEach {
            assertEquals(0L, it.fuelPesosPerDay)
            assertFalse(it.needsLicense)
            assertNull(it.leasePesosPerDay)
        }
        assertEquals(60, shopping.tunables.mining.walkMinutes, "the kariton's quarry trip is the walk's")
    }

    @Test
    fun aKaritonIsBoughtForSixHundredAndAKindWithoutARowIsNotSold() {
        val bought = shopping.act(Action.BuyVehicle(VehicleKind.KARITON))
        assertEquals(Vehicle(VehicleKind.KARITON), bought.player.vehicles[VehicleKind.KARITON])
        assertEquals(10_000 - 600L, bought.player.cash)
        assertEquals(-600, bought.player.flowsToday[MoneyFlow.VEHICLES])
        val noMotor = shopping.copy(
            tunables = shopping.tunables.withVehicles {
                it.copy(table = it.table - VehicleKind.MOTORCYCLE - VehicleKind.TRICYCLE)
            },
        )
        for (kind in listOf(VehicleKind.MOTORCYCLE, VehicleKind.TRICYCLE)) {
            assertEquals(Rejection.NotSold(kind), noMotor.refused(Action.BuyVehicle(kind)))
            assertEquals(Rejection.NotSold(kind), noMotor.buyVehicleRefusal("p1", kind))
        }
        assertEquals(Rejection.NotSold(VehicleKind.TRICYCLE), noMotor.leaseRefusal("p1"))
    }

    @Test
    fun aPlayerOwnsOneOfEachKind() {
        val both = shopping.act(Action.BuyVehicle(VehicleKind.KARITON)).act(Action.BuyVehicle(VehicleKind.BICYCLE))
        assertEquals(setOf(VehicleKind.KARITON, VehicleKind.BICYCLE), both.player.vehicles.keys)
        assertEquals(10_000 - 1_800L, both.player.cash)
        assertEquals(
            Rejection.AlreadyOwnsVehicle(VehicleKind.KARITON),
            both.refused(Action.BuyVehicle(VehicleKind.KARITON)),
        )
        assertEquals(
            Rejection.AlreadyOwnsVehicle(VehicleKind.BICYCLE),
            both.refused(Action.BuyVehicle(VehicleKind.BICYCLE)),
        )
    }

    @Test
    fun ridingOneAtATimeSwitchesAndBothWearTheNightAfter() {
        val both = shopping.act(Action.BuyVehicle(VehicleKind.KARITON)).act(Action.BuyVehicle(VehicleKind.BICYCLE))
        assertEquals(
            Rejection.NoVehicle,
            shopping.act(Action.BuyVehicle(VehicleKind.KARITON)).refused(Action.RideVehicle(VehicleKind.BICYCLE)),
        )
        val onBike = both.act(Action.RideVehicle(VehicleKind.BICYCLE))
        assertEquals(VehicleKind.BICYCLE, onBike.player.riding)
        val onCart = onBike.act(Action.RideVehicle(VehicleKind.KARITON))
        assertEquals(VehicleKind.KARITON, onCart.player.riding)
        assertEquals(onCart.player.vehicles.getValue(VehicleKind.KARITON), onCart.player.ridden)
        val night = onCart.act(Action.Sleep)
        assertNull(night.player.riding)
        assertEquals(98, night.player.vehicles.getValue(VehicleKind.BICYCLE).condition)
        assertEquals(99, night.player.vehicles.getValue(VehicleKind.KARITON).condition)
    }

    @Test
    fun eachVehicleIsRepairedOnItsOwn() {
        val both = shopping.withBike(condition = 40).withPlayer {
            it.copy(vehicles = it.vehicles + (VehicleKind.KARITON to Vehicle(VehicleKind.KARITON, condition = 30)))
        }
        assertEquals(60L, both.vehicleRepairPrice(VehicleKind.KARITON))
        val fixed = both.act(Action.RepairVehicle(VehicleKind.KARITON))
        assertEquals(100, fixed.player.vehicles.getValue(VehicleKind.KARITON).condition)
        assertEquals(40, fixed.player.bike?.condition)
        assertEquals(10_000 - 60L, fixed.player.cash)
        assertEquals(Rejection.NoVehicle, shopping.refused(Action.RepairVehicle(VehicleKind.KARITON)))
    }

    @Test
    fun theQuarryCarryIsTheVehiclesCargoOrTheBackpacksWhicheverIsMore() {
        val kariton = rider.withPlayer {
            it.copy(vehicles = it.vehicles + (VehicleKind.KARITON to Vehicle(VehicleKind.KARITON)))
        }
        fun GameState.carryKg() = tunables.carryGrams(player) / 1_000
        assertEquals(20, kariton.act(Action.GoToQuarry()).carryKg(), "by jeep")
        assertEquals(20, kariton.act(Action.GoToQuarry(walk = true)).carryKg(), "on foot")
        assertEquals(30, kariton.act(Action.GoToQuarry(by = VehicleKind.BICYCLE)).carryKg())
        val byCart = kariton.act(Action.GoToQuarry(by = VehicleKind.KARITON))
        assertEquals(60, byCart.carryKg())
        assertEquals(kariton.player.clock + 60, byCart.player.clock, "a kariton is pushed: the walk's 60 min")
        assertEquals(byCart.date.day, byCart.player.vehicles.getValue(VehicleKind.KARITON).riddenOn)
        val pack = kariton.withPlayer { it.copy(mining = it.mining.copy(backpack = true)) }
        assertEquals(30, pack.act(Action.GoToQuarry()).carryKg(), "the backpack alone")
        assertEquals(30, pack.act(Action.GoToQuarry(by = VehicleKind.BICYCLE)).carryKg(), "the higher of 30 and 30")
        assertEquals(60, pack.act(Action.GoToQuarry(by = VehicleKind.KARITON)).carryKg())
        val back = byCart.act(Action.LeaveQuarry(by = VehicleKind.KARITON))
        assertNull(back.player.mining.tripCargoKg)
        assertEquals(20, back.carryKg())
        // The trip's cargo ends with the night too.
        assertNull(byCart.act(Action.Sleep).player.mining.tripCargoKg)
    }

    @Test
    fun netWorthCountsHalfOfEachVehicle() {
        val both = shopping.withBike().withPlayer {
            it.copy(vehicles = it.vehicles + (VehicleKind.KARITON to Vehicle(VehicleKind.KARITON)))
        }
        assertEquals(900L, both.netWorth("p1") - shopping.netWorth("p1"))
        assertEquals(900L, both.propertyValue(both.player) - shopping.propertyValue(shopping.player))
    }

    @Test
    fun aVersion70SaveMovesItsBicycleIntoTheMap() {
        val root = Json.parseToJsonElement(SaveCodec.encode(shopping)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val oldBike = buildJsonObject {
            put("kind", "BICYCLE")
            put("condition", 70)
            put("riddenOn", 1)
            put("riding", true)
        }
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                val p = it.jsonObject
                val mining = JsonObject(p.getValue("mining").jsonObject - "tripCargoKg")
                JsonObject(p - "vehicles" - "riding" + ("vehicle" to oldBike) + ("mining" to mining))
            },
        )
        val oldTunables = buildJsonObject {
            put("bicyclePrice", 1_500)
            put("bicycleWearPerDay", 3)
            put("bicycleQuarryMinutes", 20)
            put("repairPercent", 12)
            put("wornBelow", 50)
            put("valuePercent", 50)
            put("footCrossMinutes", 20)
            put("bicycleCrossMinutes", 10)
            put("bicycleCargoKg", 35)
            put("footTilesPerWalk", 6)
            put("bicycleTilesPerWalk", 10)
        }
        val old = JsonObject(
            state + ("players" to players) + (
                "tunables" to JsonObject(
                    tunables + (
                        "government" to JsonObject(
                            government + ("town" to JsonObject(town + ("vehicles" to oldTunables))),
                        )
                        ),
                )
                ),
        )
        val v70 = JsonObject(root + ("version" to JsonPrimitive(70)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v70.toString()))
        assertEquals(70, loaded.fromVersion)
        assertEquals(
            mapOf(VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE, condition = 70, riddenOn = 1)),
            loaded.state.player.vehicles,
        )
        assertEquals(VehicleKind.BICYCLE, loaded.state.player.riding)
        assertNull(loaded.state.player.mining.tripCargoKg)
        val vehicles = loaded.state.tunables.government.town.vehicles
        // CTL-1022's version 84 marks the bicycle's row rain-slowed on the way up.
        assertEquals(
            VehicleSpec(
                pricePesos = 1_500,
                minutesAcross = 10,
                cargoKg = 35,
                wearPerDay = 3,
                quarryMinutes = 20,
                rainSlowed = true,
            ),
            vehicles.table[VehicleKind.BICYCLE],
        )
        assertEquals(VehicleTunables().table[VehicleKind.KARITON], vehicles.table[VehicleKind.KARITON])
        assertEquals(12, vehicles.repairPercent)
        // A v70 player without a vehicle has none, on foot.
        val bikeless = JsonArray(players.map { JsonObject(it.jsonObject + ("vehicle" to JsonNull)) })
        val none =
            JsonObject(root + ("version" to JsonPrimitive(70)) + ("state" to JsonObject(old + ("players" to bikeless))))
        val noneLoaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(none.toString()))
        assertEquals(emptyMap(), noneLoaded.state.player.vehicles)
        assertNull(noneLoaded.state.player.riding)
    }
}
