package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-1022: rain slows bicycles and karitons on the dirt roads; motor vehicles and walking are unchanged. */
class RainSlowsVehiclesTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.owning(kind: VehicleKind, condition: Int = 100) =
        withPlayer { it.copy(vehicles = it.vehicles + (kind to Vehicle(kind, condition))) }

    /** A licensed worker with the pass and the road built, in the village at 06:00 on a dry day. */
    private val dry = GameState.newWorker(seed = 1).let { it.copy(projects = it.projects + TownProject.QUARRY_ROAD) }
        .withPlayer {
            it.copy(
                clock = Clock.at(6, 0),
                stamina = 500,
                cash = 10_000,
                mining = it.mining.copy(pass = true),
                license = License(sinceDay = 1),
            )
        }
        .copy(weather = Weather.CLEAR, stormToday = null)

    private val rainy = dry.copy(weather = Weather.RAIN)

    private val stormy = dry.copy(stormToday = Storm(StormStrength.STORM, dry.date, dry.date, cropLossPercent = 10))

    private fun GameState.tripMinutes(kind: VehicleKind): Int {
        val there = owning(kind).act(Action.GoToQuarry(by = kind))
        return there.player.clock.minutes - player.clock.minutes
    }

    @Test
    fun theRowsAndTheNumber() {
        val table = VehicleTunables().table
        assertTrue(table.getValue(VehicleKind.KARITON).rainSlowed)
        assertTrue(table.getValue(VehicleKind.BICYCLE).rainSlowed)
        VehicleKind.entries.filter { it != VehicleKind.KARITON && it != VehicleKind.BICYCLE }
            .forEach { assertFalse(table.getValue(it).rainSlowed, "$it") }
        assertEquals(150, VehicleTunables().rainSlowPercent)
    }

    @Test
    fun aWetDayIsRainOrAStorm() {
        assertFalse(dry.wetToday)
        assertTrue(rainy.wetToday)
        assertTrue(stormy.wetToday)
    }

    @Test
    fun aRainyQuarryTripByBicycleOrKaritonTakesHalfAgainRoundedUp() {
        assertEquals(25, dry.tripMinutes(VehicleKind.BICYCLE))
        assertEquals(38, rainy.tripMinutes(VehicleKind.BICYCLE))
        assertEquals(38, stormy.tripMinutes(VehicleKind.BICYCLE))
        assertEquals(60, dry.tripMinutes(VehicleKind.KARITON))
        assertEquals(90, rainy.tripMinutes(VehicleKind.KARITON))
        // The way back too.
        val there = rainy.owning(VehicleKind.BICYCLE).act(Action.GoToQuarry(by = VehicleKind.BICYCLE))
        val back = there.act(Action.LeaveQuarry(by = VehicleKind.BICYCLE))
        assertEquals(there.player.clock + 38, back.player.clock)
    }

    @Test
    fun aMotorcycleAndWalkingAreUnchanged() {
        assertEquals(15, dry.tripMinutes(VehicleKind.MOTORCYCLE))
        assertEquals(15, rainy.tripMinutes(VehicleKind.MOTORCYCLE))
        assertEquals(18, rainy.tripMinutes(VehicleKind.TRICYCLE))
        val walked = rainy.act(Action.GoToQuarry(walk = true))
        assertEquals(rainy.player.clock + rainy.tunables.mining.walkMinutes, walked.player.clock)
    }

    @Test
    fun aWornBicycleStaysAtWalkingPaceInTheRain() {
        val worn = rainy.owning(VehicleKind.BICYCLE, condition = 49)
        val there = worn.act(Action.GoToQuarry(by = VehicleKind.BICYCLE))
        assertEquals(worn.player.clock + 60, there.player.clock)
    }

    @Test
    fun theCrossingReadsTheRainMinutes() {
        val t = dry.tunables
        assertEquals(12, t.crossMinutes(VehicleKind.BICYCLE, wet = false))
        assertEquals(18, t.crossMinutes(VehicleKind.BICYCLE, wet = true))
        assertEquals(30, t.crossMinutes(VehicleKind.KARITON, wet = true))
        assertEquals(7, t.crossMinutes(VehicleKind.MOTORCYCLE, wet = true))
        assertEquals(38, t.quarryTripMinutes(VehicleKind.BICYCLE, wet = true))
        assertEquals(25, t.quarryTripMinutes(VehicleKind.BICYCLE, wet = false))
    }

    @Test
    fun aVersion83SaveMarksTheKaritonAndTheBicycleRainSlowed() {
        val root = Json.parseToJsonElement(SaveCodec.encode(dry)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val vehicles = town.getValue("vehicles").jsonObject
        val table = vehicles.getValue("table").jsonObject
        // A v83 row has no rainSlowed key; the saved bicycle row has its own price.
        val oldBike = Json.encodeToJsonElement(
            VehicleSpec.serializer(),
            VehicleSpec(pricePesos = 1_500, minutesAcross = 12, cargoKg = 30, wearPerDay = 2, quarryMinutes = 25),
        ).jsonObject.let { JsonObject(it - "rainSlowed") }
        val oldTable = JsonObject(
            table.mapValues { (_, row) -> JsonObject(row.jsonObject - "rainSlowed") } + ("BICYCLE" to oldBike),
        )
        val oldVehicles = JsonObject(vehicles - "rainSlowPercent" + ("table" to oldTable))
        val old = JsonObject(
            state + (
                "tunables" to JsonObject(
                    tunables + (
                        "government" to JsonObject(
                            government + ("town" to JsonObject(town + ("vehicles" to oldVehicles))),
                        )
                        ),
                )
                ),
        )
        val v83 = JsonObject(root + ("version" to JsonPrimitive(83)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v83.toString()))
        assertEquals(83, loaded.fromVersion)
        val loadedVehicles = loaded.state.tunables.government.town.vehicles
        val bike = loadedVehicles.table.getValue(VehicleKind.BICYCLE)
        assertTrue(bike.rainSlowed)
        assertEquals(1_500L, bike.pricePesos, "saved values kept")
        assertTrue(loadedVehicles.table.getValue(VehicleKind.KARITON).rainSlowed)
        assertFalse(loadedVehicles.table.getValue(VehicleKind.MOTORCYCLE).rainSlowed)
        assertFalse(loadedVehicles.table.getValue(VehicleKind.JEEPNEY).rainSlowed)
        assertEquals(150, loadedVehicles.rainSlowPercent)
    }

    @Test
    fun saveRoundTrip() {
        val state = rainy.owning(VehicleKind.BICYCLE)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(state, loaded.state)
    }
}
