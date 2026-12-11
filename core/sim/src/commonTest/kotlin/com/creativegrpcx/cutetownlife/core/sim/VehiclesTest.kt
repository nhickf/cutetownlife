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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-1001: the bicycle, bought and repaired at the Hardware Store, ridden to the quarry, worn by the days it is ridden. */
class VehiclesTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun GameState.withBike(condition: Int = 100, riddenOn: Int? = null, riding: Boolean = false) =
        withPlayer { it.copy(vehicle = Vehicle(VehicleKind.BICYCLE, condition, riddenOn, riding)) }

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
        assertEquals(Vehicle(VehicleKind.BICYCLE), bought.player.vehicle)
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
        assertEquals(Rejection.NoVehicle, shopping.refused(Action.RideVehicle(true)))
        val bike = shopping.withBike()
        val on = bike.act(Action.RideVehicle(true))
        assertTrue(on.player.riding)
        assertEquals(on.date.day, on.player.vehicle?.riddenOn)
        assertEquals(bike.player.clock, on.player.clock)
        assertEquals(bike.player.stamina, on.player.stamina)
        val off = on.act(Action.RideVehicle(false))
        assertFalse(off.player.riding)
        assertEquals(on.date.day, off.player.vehicle?.riddenOn)
    }

    @Test
    fun aBicycleWearsOnlyTheNightAfterARiddenDayAndNeverBelowZero() {
        val ridden = shopping.withBike().act(Action.RideVehicle(true)).act(Action.Sleep)
        assertEquals(98, ridden.player.vehicle?.condition)
        assertFalse(ridden.player.riding)
        val rested = ridden.act(Action.Sleep) // not ridden that day
        assertEquals(98, rested.player.vehicle?.condition)
        val worn = shopping.withBike(condition = 1).act(Action.RideVehicle(true)).act(Action.Sleep)
        assertEquals(0, worn.player.vehicle?.condition)
    }

    @Test
    fun aRepairBringsItBackToHundredForAFlowOfRepairs() {
        val worn = shopping.withBike(condition = 40)
        val fixed = worn.act(Action.RepairVehicle)
        assertEquals(100, fixed.player.vehicle?.condition)
        assertEquals(10_000 - 120L, fixed.player.cash)
        assertEquals(-120, fixed.player.flowsToday[MoneyFlow.REPAIRS])
        assertEquals(Rejection.NotWorn, fixed.refused(Action.RepairVehicle))
        assertEquals(Rejection.NoVehicle, shopping.refused(Action.RepairVehicle))
        assertEquals(
            Rejection.HardwareStoreClosed,
            worn.withPlayer { it.copy(clock = Clock.at(7, 0)) }.refused(Action.RepairVehicle),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 120, available = 119),
            worn.withPlayer { it.copy(cash = 119) }.refused(Action.RepairVehicle),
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

    private fun GameState.withBikeless() = withPlayer { it.copy(vehicle = null) }

    @Test
    fun theQuarryByBicycleTakesTwentyFiveMinutesEachWayAndCostsNoFare() {
        val by = VehicleKind.BICYCLE
        val there = rider.act(Action.GoToQuarry(by = by))
        assertTrue(there.player.mining.atQuarry)
        assertEquals(rider.player.clock + 25, there.player.clock)
        assertNull(there.player.flowsToday[MoneyFlow.FARES])
        assertEquals(rider.player.cash, there.player.cash)
        assertEquals(there.date.day, there.player.vehicle?.riddenOn)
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
        assertEquals(70, SaveCodec.CURRENT_VERSION)
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val players = state.getValue("players")
        assertNotNull(players)
        val old = JsonObject(
            state + (
                "tunables" to JsonObject(
                    tunables + ("government" to JsonObject(government + ("town" to JsonObject(town - "vehicles")))),
                )
                ),
        )
        val v69 = JsonObject(root + ("version" to JsonPrimitive(69)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v69.toString()))
        assertEquals(69, loaded.fromVersion)
        assertEquals(VehicleTunables(), loaded.state.tunables.government.town.vehicles)
        assertEquals(played.player.vehicle, loaded.state.player.vehicle)
        // An older save without the field at all: nobody owns one.
        val noField = shopping.withBikeless()
        assertNull(noField.player.vehicle)
    }
}
