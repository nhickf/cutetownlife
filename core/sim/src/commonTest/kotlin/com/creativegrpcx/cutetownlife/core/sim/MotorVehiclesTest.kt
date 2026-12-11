package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** [VehicleTunables] changed by [change], for tests. */
internal fun Tunables.withVehicles(change: (VehicleTunables) -> VehicleTunables): Tunables =
    copy(government = government.copy(town = government.town.copy(vehicles = change(government.town.vehicles))))

/** CTL-1004: the motorcycle and the tricycle, the license to ride them, fuel, and leasing Raf's tricycle. */
class MotorVehiclesTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private val GameState.night: PlayerNight get() = assertNotNull(lastNight).players.single()

    private val shopping = GameState.newFarmer(seed = 1).withPlayer { it.copy(clock = Clock.at(9, 0), cash = 30_000) }

    private val licensed = shopping.withPlayer { it.copy(license = License(sinceDay = 1)) }

    private fun GameState.owning(kind: VehicleKind) =
        withPlayer { it.copy(vehicles = it.vehicles + (kind to Vehicle(kind))) }

    @Test
    fun theMotorcycleAndTheTricycleRows() {
        val table = VehicleTunables().table
        assertEquals(
            VehicleSpec(
                pricePesos = 12_000,
                minutesAcross = 7,
                cargoKg = 40,
                fuelPesosPerDay = 20,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 15,
            ),
            table[VehicleKind.MOTORCYCLE],
        )
        assertEquals(
            VehicleSpec(
                pricePesos = 18_000,
                minutesAcross = 8,
                cargoKg = 150,
                fuelPesosPerDay = 30,
                needsLicense = true,
                wearPerDay = 3,
                quarryMinutes = 18,
                leasePesosPerDay = 300,
            ),
            table[VehicleKind.TRICYCLE],
        )
        assertEquals(VehicleKind.entries.toSet(), table.keys)
        assertEquals(130, VehicleTunables().fuelHikePercent)
    }

    @Test
    fun bothAreBoughtWithoutALicenseAtTheirPrices() {
        val moto = shopping.act(Action.BuyVehicle(VehicleKind.MOTORCYCLE))
        assertEquals(Vehicle(VehicleKind.MOTORCYCLE), moto.player.vehicles[VehicleKind.MOTORCYCLE])
        assertEquals(30_000 - 12_000L, moto.player.cash)
        val both = moto.act(Action.BuyVehicle(VehicleKind.TRICYCLE))
        assertEquals(30_000 - 30_000L, both.player.cash)
        assertEquals(-30_000, both.player.flowsToday[MoneyFlow.VEHICLES])
        assertNull(both.player.license)
    }

    @Test
    fun ridingAMotorVehicleNeedsALicense() {
        val owner = shopping.owning(VehicleKind.MOTORCYCLE).owning(VehicleKind.TRICYCLE).owning(VehicleKind.BICYCLE)
        for (kind in listOf(VehicleKind.MOTORCYCLE, VehicleKind.TRICYCLE)) {
            assertEquals(Rejection.NeedsLicense(kind), owner.refused(Action.RideVehicle(kind)))
        }
        assertEquals(VehicleKind.BICYCLE, owner.act(Action.RideVehicle(VehicleKind.BICYCLE)).player.riding)
        val driver = owner.withPlayer { it.copy(license = License(sinceDay = 1)) }
        val onMoto = driver.act(Action.RideVehicle(VehicleKind.MOTORCYCLE))
        assertEquals(VehicleKind.MOTORCYCLE, onMoto.player.riding)
        assertEquals(onMoto.date.day, onMoto.player.ridden?.riddenOn)
    }

    @Test
    fun theQuarryByMotorVehicleNeedsALicenseAndCarriesItsCargo() {
        val rider = GameState.newWorker(seed = 1).let { it.copy(projects = it.projects + TownProject.QUARRY_ROAD) }
            .withPlayer { it.copy(clock = Clock.at(6, 0), stamina = 500, mining = it.mining.copy(pass = true)) }
            .owning(VehicleKind.MOTORCYCLE).owning(VehicleKind.TRICYCLE)
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.MOTORCYCLE),
            rider.refused(Action.GoToQuarry(by = VehicleKind.MOTORCYCLE)),
        )
        val driver = rider.withPlayer { it.copy(license = License(sinceDay = 1)) }
        fun GameState.carryKg() = tunables.carryGrams(player) / 1_000
        val byMoto = driver.act(Action.GoToQuarry(by = VehicleKind.MOTORCYCLE))
        assertEquals(driver.player.clock + 15, byMoto.player.clock)
        assertEquals(40, byMoto.carryKg())
        val byTrike = driver.act(Action.GoToQuarry(by = VehicleKind.TRICYCLE))
        assertEquals(driver.player.clock + 18, byTrike.player.clock)
        assertEquals(150, byTrike.carryKg())
        assertEquals(byTrike.date.day, byTrike.player.vehicles.getValue(VehicleKind.TRICYCLE).riddenOn)
    }

    @Test
    fun fuelIsChargedOnlyTheNightAfterARiddenDay() {
        val owner = licensed.owning(VehicleKind.MOTORCYCLE).owning(VehicleKind.TRICYCLE)
        val parked = owner.act(Action.Sleep)
        assertEquals(0L, parked.night.fuel)
        assertNull(parked.night.flows[MoneyFlow.FUEL])
        val ridden = owner.act(Action.RideVehicle(VehicleKind.MOTORCYCLE)).act(Action.Sleep)
        assertEquals(20L, ridden.night.fuel)
        assertEquals(-20L, ridden.night.flows[MoneyFlow.FUEL])
        assertEquals(97, ridden.player.vehicles.getValue(VehicleKind.MOTORCYCLE).condition)
        // Both ridden today: both tanks.
        val both = owner.act(Action.RideVehicle(VehicleKind.MOTORCYCLE)).act(Action.RideVehicle(VehicleKind.TRICYCLE))
            .act(Action.Sleep)
        assertEquals(50L, both.night.fuel)
        // The next day parked: no fuel.
        val next = ridden.withPlayer { it.copy(clock = Clock.at(9, 0)) }.act(Action.Sleep)
        assertEquals(0L, next.night.fuel)
        assertEquals(FlowClass.SINK, MoneyFlow.FUEL.flowClass)
        // A bicycle or a kariton burns none.
        assertEquals(0L, owner.fuelPrice(VehicleKind.BICYCLE))
        assertEquals(0L, owner.fuelPrice(VehicleKind.KARITON))
    }

    @Test
    fun aFuelHikeRaisesFuelToOneThirtyPercent() {
        val event = EconomyEvent(EconomyEventKind.FUEL_HIKE, startDay = 1, days = 14, strength = 20)
        val hike = licensed.owning(VehicleKind.MOTORCYCLE).owning(VehicleKind.TRICYCLE)
            .copy(economyEvents = listOf(event))
        assertEquals(26L, hike.fuelPrice(VehicleKind.MOTORCYCLE))
        assertEquals(39L, hike.fuelPrice(VehicleKind.TRICYCLE))
        val night = hike.act(Action.RideVehicle(VehicleKind.MOTORCYCLE)).act(Action.Sleep)
        assertEquals(26L, night.night.fuel)
        // Once the hike is over, the row's fuel again.
        val after = hike.copy(
            economyEvents = listOf(EconomyEvent(EconomyEventKind.FUEL_HIKE, startDay = 20, days = 14, strength = 20)),
        )
        assertEquals(20L, after.fuelPrice(VehicleKind.MOTORCYCLE))
    }

    @Test
    fun fuelAndTheBoundaryCashCantCoverBecomeDebt() {
        val broke = licensed.withPlayer { it.copy(cash = 0) }
        val baseline = broke.act(Action.Sleep).player.debt
        val moto = broke.owning(
            VehicleKind.MOTORCYCLE,
        ).act(Action.RideVehicle(VehicleKind.MOTORCYCLE)).act(Action.Sleep)
        assertEquals(baseline + 20, moto.player.debt)
        val leased = broke.act(Action.LeaseTricycle()).act(Action.Sleep)
        assertEquals(baseline + 300, leased.player.debt)
    }

    @Test
    fun leasingRafsTricycle() {
        val leased = shopping.act(Action.LeaseTricycle())
        assertEquals(Lease(VehicleKind.TRICYCLE, since = 1), leased.player.lease)
        assertEquals(Vehicle(VehicleKind.TRICYCLE, leased = true), leased.player.vehicles[VehicleKind.TRICYCLE])
        assertEquals(30_000L, leased.player.cash, "nothing paid now")
        assertEquals(shopping.player.clock + shopping.tunables.errandCost.minutes, leased.player.clock)
        assertEquals(Rejection.Leasing(VehicleKind.TRICYCLE), leased.refused(Action.LeaseTricycle()))
        assertEquals(Rejection.Leasing(VehicleKind.TRICYCLE), leased.refused(Action.BuyVehicle(VehicleKind.TRICYCLE)))
        assertEquals(
            Rejection.AlreadyOwnsVehicle(VehicleKind.TRICYCLE),
            shopping.owning(VehicleKind.TRICYCLE).refused(Action.LeaseTricycle()),
        )
        assertEquals(
            Rejection.HardwareStoreClosed,
            shopping.withPlayer { it.copy(clock = Clock.at(6, 0)) }.refused(Action.LeaseTricycle()),
        )
        // Riding it needs the license too.
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.TRICYCLE),
            leased.refused(Action.RideVehicle(VehicleKind.TRICYCLE)),
        )
    }

    @Test
    fun theBoundaryIsPaidEachNightAndTheOwnerKeepsItUp() {
        val leased = licensed.act(Action.LeaseTricycle())
            .withPlayer {
                it.copy(
                    vehicles = it.vehicles +
                        (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 40, leased = true)),
                )
            }
        assertEquals(Rejection.LeasedVehicle, leased.refused(Action.RepairVehicle(VehicleKind.TRICYCLE)))
        val night = leased.act(Action.RideVehicle(VehicleKind.TRICYCLE)).act(Action.Sleep)
        assertEquals(300L, night.night.lease)
        assertEquals(-300L, night.night.flows[MoneyFlow.LEASE])
        assertEquals(30L, night.night.fuel, "the rider pays the fuel")
        assertEquals(100, night.player.vehicles.getValue(VehicleKind.TRICYCLE).condition)
        assertEquals(FlowClass.SINK, MoneyFlow.LEASE.flowClass)
        // Parked, the boundary is still due.
        val parked = night.withPlayer { it.copy(clock = Clock.at(9, 0)) }.act(Action.Sleep)
        assertEquals(300L, parked.night.lease)
        assertEquals(0L, parked.night.fuel)
    }

    @Test
    fun endingTheLeaseStillPaysThatDayAndStopsTheBoundary() {
        val riding = licensed.act(Action.LeaseTricycle()).act(Action.RideVehicle(VehicleKind.TRICYCLE))
        val clock = riding.player.clock
        val ended = riding.act(Action.EndLease)
        assertNull(ended.player.lease)
        assertNull(ended.player.vehicles[VehicleKind.TRICYCLE])
        assertNull(ended.player.riding)
        assertEquals(clock, ended.player.clock, "no clock")
        assertEquals(Rejection.NotLeasing, ended.refused(Action.EndLease))
        assertEquals(LeaseEnded(VehicleKind.TRICYCLE, day = 1, ridden = true), ended.player.leaseEnded)
        val night = ended.act(Action.Sleep)
        assertEquals(300L, night.night.lease, "the day it was held still pays its boundary")
        assertEquals(30L, night.night.fuel, "and its fuel: it was ridden")
        assertNull(night.player.leaseEnded)
        val nextNight = night.act(Action.Sleep)
        assertEquals(0L, nextNight.night.lease, "given back: nothing the next night")
        assertEquals(0L, nextNight.night.fuel)
        // Leased again the same day: that day is charged once.
        val again = ended.act(Action.LeaseTricycle())
        assertNull(again.player.leaseEnded)
        val twice = again.act(Action.RideVehicle(VehicleKind.TRICYCLE)).act(Action.Sleep)
        assertEquals(300L, twice.night.lease, "one boundary for the day")
        assertEquals(30L, twice.night.fuel, "one day's fuel")
        assertEquals(300L, again.act(Action.Sleep).night.lease)
        assertEquals(30L, again.act(Action.Sleep).night.fuel, "the ridden day's fuel stays once leased again")
        // Ended on a day it wasn't ridden: the boundary only.
        val parked = licensed.act(Action.LeaseTricycle()).act(Action.EndLease).act(Action.Sleep)
        assertEquals(300L, parked.night.lease)
        assertEquals(0L, parked.night.fuel)
        // Riding another kind stays on it.
        val onMoto = licensed.owning(VehicleKind.MOTORCYCLE).act(Action.LeaseTricycle())
            .act(Action.RideVehicle(VehicleKind.MOTORCYCLE)).act(Action.EndLease)
        assertEquals(VehicleKind.MOTORCYCLE, onMoto.player.riding)
    }

    @Test
    fun aLeasedTricycleIsntCountedInNetWorthOrTheLandTax() {
        val leased = shopping.act(Action.LeaseTricycle())
        assertEquals(shopping.netWorth("p1"), leased.netWorth("p1"))
        assertEquals(shopping.propertyValue(shopping.player), leased.propertyValue(leased.player))
        val owned = shopping.owning(VehicleKind.TRICYCLE)
        assertEquals(9_000L, owned.netWorth("p1") - shopping.netWorth("p1"))
        assertEquals(6_000L, shopping.owning(VehicleKind.MOTORCYCLE).netWorth("p1") - shopping.netWorth("p1"))
    }

    @Test
    fun aVersion72SaveGetsTheMotorRowsAndNoLease() {
        val root = Json.parseToJsonElement(SaveCodec.encode(shopping)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val vehicles = town.getValue("vehicles").jsonObject
        val table = vehicles.getValue("table").jsonObject
        val oldBike = Json.encodeToJsonElement(
            VehicleSpec.serializer(),
            VehicleSpec(pricePesos = 1_500, minutesAcross = 12, cargoKg = 30, wearPerDay = 2, quarryMinutes = 25),
        )
        val oldTable = JsonObject(table - "MOTORCYCLE" - "TRICYCLE" + ("BICYCLE" to oldBike))
        val oldVehicles = JsonObject(vehicles - "fuelHikePercent" + ("table" to oldTable))
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "lease") })
        val old = JsonObject(
            state + ("players" to players) + (
                "tunables" to JsonObject(
                    tunables + (
                        "government" to JsonObject(
                            government + ("town" to JsonObject(town + ("vehicles" to oldVehicles))),
                        )
                        ),
                )
                ),
        )
        val v72 = JsonObject(root + ("version" to JsonPrimitive(72)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v72.toString()))
        assertEquals(72, loaded.fromVersion)
        assertNull(loaded.state.player.lease)
        val loadedTable = loaded.state.tunables.government.town.vehicles.table
        assertEquals(1_500L, loadedTable.getValue(VehicleKind.BICYCLE).pricePesos, "a saved row is kept")
        assertEquals(VehicleTunables.DEFAULT_TABLE[VehicleKind.MOTORCYCLE], loadedTable[VehicleKind.MOTORCYCLE])
        assertEquals(VehicleTunables.DEFAULT_TABLE[VehicleKind.TRICYCLE], loadedTable[VehicleKind.TRICYCLE])
        assertEquals(130, loaded.state.tunables.government.town.vehicles.fuelHikePercent)
        assertTrue(loaded.state.player.vehicles.values.none { it.leased })
    }
}
