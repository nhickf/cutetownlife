package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-1013: leasing your tricycle to another player, and a fleet of up to three. */
class LeaseOutTest {
    private val tri = VehicleKind.TRICYCLE

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.with(id: String, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id: $action")
        return outcome.state
    }

    private fun GameState.refused(id: String, action: Action): Rejection? {
        val outcome = reduce(this, PlayerAction(id, action))
        if (outcome.rejection != null) assertEquals(this, outcome.state, "a refusal changes nothing")
        return outcome.rejection
    }

    private fun GameState.sleepAll(): GameState = players.fold(this) { s, p -> s.act(p.id, Action.Sleep) }

    private fun GameState.night(id: String): PlayerNight = assertNotNull(lastNight).players.single { it.playerId == id }

    /**
     * Day 5 (no payday, no season's first night, no event in a first season), clear, no storms, 09:00: p1 owns a
     * tricycle, p2 (another human) owns none; both licensed, ₱5,000 cash.
     */
    private val world: GameState = GameState.newFarmer(seed = 1).let { state ->
        val owner = state.players.single().copy(
            vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 80)),
        )
        val lessee = GameState.newVendor(seed = 1).players.single().copy(id = "p2", name = "Mara")
        state.copy(
            players = listOf(owner, lessee).map {
                it.copy(clock = Clock.at(9, 0), cash = 5_000, license = License(sinceDay = 1))
            },
            tunables = state.tunables.copy(stormTenthsPerSeason = emptyMap()),
            date = GameDate(5),
            weather = Weather.CLEAR,
        )
    }

    private val offered = world.act("p1", Action.OfferLease(pesosPerDay = 350))

    private val leased = offered.act("p2", Action.LeaseTricycle(fromPlayer = "p1"))

    @Test
    fun offeringAndWithdrawingAnErrandAndTheRefusals() {
        assertEquals(listOf(LeaseOffer("p1", tri, 350)), offered.leaseOffers)
        assertEquals(world.p("p1").clock + world.tunables.errandCost.minutes, offered.p("p1").clock)
        assertEquals(200L..400L, world.boundaryRange())
        // The boundary's band, after inflation.
        assertEquals(Rejection.BoundaryOutOfRange(200, 400), world.refused("p1", Action.OfferLease(pesosPerDay = 199)))
        assertEquals(Rejection.BoundaryOutOfRange(200, 400), world.refused("p1", Action.OfferLease(pesosPerDay = 401)))
        assertNull(world.refused("p1", Action.OfferLease(pesosPerDay = 200)))
        assertNull(world.refused("p1", Action.OfferLease(pesosPerDay = 400)))
        // No tricycle, another kind, the store closed, one open offer.
        assertEquals(Rejection.NoVehicle, world.refused("p2", Action.OfferLease(pesosPerDay = 300)))
        assertEquals(
            Rejection.NotSold(VehicleKind.BICYCLE),
            world.refused("p1", Action.OfferLease(VehicleKind.BICYCLE, pesosPerDay = 300)),
        )
        assertEquals(
            Rejection.HardwareStoreClosed,
            world.with("p1") { it.copy(clock = Clock.at(6, 0)) }.refused("p1", Action.OfferLease(pesosPerDay = 300)),
        )
        assertEquals(Rejection.LeaseOffered, offered.refused("p1", Action.OfferLease(pesosPerDay = 300)))
        // A tricycle ridden today, being ridden, broken or out with the hired driver isn't free to lease.
        val riding = world.act("p1", Action.RideVehicle(tri))
        assertEquals(Rejection.NoVehicle, riding.refused("p1", Action.OfferLease(pesosPerDay = 300)))
        assertEquals(
            Rejection.NoVehicle,
            riding.act("p1", Action.RideVehicle(null)).refused("p1", Action.OfferLease(pesosPerDay = 300)),
        )
        assertEquals(
            Rejection.NoVehicle,
            world.with("p1") { it.copy(driver = HiredDriver(tri, since = 4)) }
                .refused("p1", Action.OfferLease(pesosPerDay = 300)),
        )
        assertEquals(
            Rejection.NoVehicle,
            world.with("p1") { it.copy(vehicles = mapOf(tri to Vehicle(tri, broken = true))) }
                .refused("p1", Action.OfferLease(pesosPerDay = 300)),
        )
        // Brains never lease.
        assertEquals(
            Rejection.HumansOnly,
            world.with("p1") { it.copy(human = false) }.refused("p1", Action.OfferLease(pesosPerDay = 300)),
        )
        // Withdrawing: no clock; then nothing to withdraw.
        val withdrawn = offered.act("p1", Action.WithdrawLease)
        assertTrue(withdrawn.leaseOffers.isEmpty())
        assertEquals(offered.p("p1").clock, withdrawn.p("p1").clock)
        assertEquals(Rejection.NoLeaseOffer, withdrawn.refused("p1", Action.WithdrawLease))
        assertEquals(Rejection.NoLeaseOffer, world.refused("p1", Action.WithdrawLease))
        // Taken, the offer is gone: nothing to withdraw while someone leases it.
        assertEquals(Rejection.NoLeaseOffer, leased.refused("p1", Action.WithdrawLease))
    }

    @Test
    fun leasingFromAPlayerMovesTheTricycleAndTheOwnerCantRideIt() {
        val lessee = leased.p("p2")
        assertEquals(Vehicle(tri, condition = 80, leased = true, owner = "p1"), lessee.vehicles[tri])
        assertEquals(Lease(tri, since = 5, owner = "p1", pesos = 350), lessee.lease)
        assertEquals(offered.p("p2").clock + world.tunables.errandCost.minutes, lessee.clock)
        assertEquals(offered.p("p2").cash, lessee.cash, "nothing paid now")
        val owner = leased.p("p1")
        assertNull(owner.vehicles[tri])
        assertEquals(listOf(LeasedOutTricycle(tri, "p2", 350, since = 5)), owner.leasedOut)
        assertEquals(1, owner.tricyclesOwned)
        assertTrue(leased.leaseOffers.isEmpty())
        // The owner can't ride it, nor take it to the quarry.
        assertEquals(Rejection.LeasedOut(tri), leased.refused("p1", Action.RideVehicle(tri)))
        // The lessee rides it.
        assertEquals(tri, leased.act("p2", Action.RideVehicle(tri)).p("p2").riding)
    }

    @Test
    fun theLeaseFromAPlayerRefusals() {
        // No offer, the player's own offer, a withdrawn one.
        assertEquals(Rejection.OfferGone, world.refused("p2", Action.LeaseTricycle(fromPlayer = "p1")))
        // The owner can't take their own offer: they own a tricycle.
        assertEquals(Rejection.AlreadyOwnsVehicle(tri), offered.refused("p1", Action.LeaseTricycle(fromPlayer = "p1")))
        assertEquals(
            Rejection.OfferGone,
            offered.act("p1", Action.WithdrawLease).refused("p2", Action.LeaseTricycle(fromPlayer = "p1")),
        )
        assertEquals(Rejection.OfferGone, offered.refused("p2", Action.LeaseTricycle(fromPlayer = "nobody")))
        // The owner rode it after offering: not free today.
        val rode = offered.act("p1", Action.RideVehicle(tri)).act("p1", Action.RideVehicle(null))
        assertEquals(Rejection.OfferGone, rode.refused("p2", Action.LeaseTricycle(fromPlayer = "p1")))
        // CTL-1004's refusals hold: the store's hours, already leasing, owning one.
        assertEquals(
            Rejection.HardwareStoreClosed,
            offered.with("p2") {
                it.copy(clock = Clock.at(6, 0))
            }.refused("p2", Action.LeaseTricycle(fromPlayer = "p1")),
        )
        assertEquals(
            Rejection.Leasing(tri),
            offered.act("p2", Action.LeaseTricycle()).refused("p2", Action.LeaseTricycle(fromPlayer = "p1")),
        )
        assertEquals(
            Rejection.AlreadyOwnsVehicle(tri),
            offered.with("p2") { it.copy(vehicles = mapOf(tri to Vehicle(tri))) }
                .refused("p2", Action.LeaseTricycle(fromPlayer = "p1")),
        )
        // An owner whose tricycles are all leased out leases none from Raf.
        assertEquals(Rejection.AlreadyOwnsVehicle(tri), leased.refused("p1", Action.LeaseTricycle()))
        // Raf's lease is as before: no owner, no pesos.
        assertEquals(Lease(tri, since = 5), world.act("p2", Action.LeaseTricycle()).p("p2").lease)
    }

    @Test
    fun theBoundaryIsPaidEachNightFromTheLesseeToTheOwner() {
        val ridden = leased.act("p2", Action.RideVehicle(tri))
        val night = ridden.sleepAll()
        assertEquals(-350L, night.night("p2").boundary)
        assertEquals(350L, night.night("p1").boundary)
        assertEquals(-350L, night.night("p2").flows[MoneyFlow.BOUNDARY])
        assertEquals(350L, night.night("p1").flows[MoneyFlow.BOUNDARY])
        assertEquals(FlowClass.TRANSFER, MoneyFlow.BOUNDARY.flowClass)
        // Fuel is the lessee's; nothing to Raf.
        assertEquals(-ridden.fuelPrice(tri), night.night("p2").flows[MoneyFlow.FUEL])
        assertNull(night.night("p1").flows[MoneyFlow.FUEL])
        assertNull(night.night("p2").flows[MoneyFlow.LEASE])
        assertEquals(0L, night.night("p2").lease)
        // Every night while leased.
        val second = night.sleepAll()
        assertEquals(-350L, second.night("p2").boundary)
        assertEquals(350L, second.night("p1").boundary)
    }

    @Test
    fun aShortLesseeOwesItAsDebtAndTheOwnerPaysDebtFirst() {
        val short = leased.with("p2") { it.copy(cash = 100, debt = 0) }.with("p1") { it.copy(debt = 200) }
        val night = short.sleepAll()
        val lessee = night.p("p2")
        val owner = night.p("p1")
        // The lessee's ₱100 goes, ₱250 more is debt (no other bill that night for the lessee).
        assertEquals(-350L, night.night("p2").flows[MoneyFlow.BOUNDARY])
        assertTrue(lessee.debt >= 250L, "the shortfall is debt")
        // The owner's ₱350 pays their ₱200 debt first.
        assertEquals(0L, owner.debt)
        assertEquals(350L, night.night("p1").flows[MoneyFlow.BOUNDARY])
    }

    @Test
    fun wearAndBreakdownsHitTheOwnersTricycleAndTheLesseeMayCallTheMechanic() {
        val night = leased.act("p2", Action.RideVehicle(tri)).sleepAll()
        // Not back at 100 as Raf's would be: it wore as the owner's.
        val wear = world.tunables.vehicleSpec(tri)!!.wearPerDay
        assertEquals(80 - wear, night.p("p2").vehicles.getValue(tri).condition)
        // A breakdown can hit it (rolled with the lessee's Labor), unlike Raf's.
        val certain = leased.copy(
            tunables = leased.tunables.copy(
                government = leased.tunables.government.copy(
                    town = leased.tunables.government.town.copy(
                        vehicles = leased.tunables.government.town.vehicles.copy(breakdownPermillePerPoint = 1_000),
                    ),
                ),
            ),
        )
        val brokeDown = certain.with("p2") {
            it.copy(vehicles = it.vehicles + (tri to it.vehicles.getValue(tri).copy(condition = 10)))
        }.act("p2", Action.RideVehicle(tri)).sleepAll()
        assertEquals(true, brokeDown.p("p2").vehicles.getValue(tri).broken)
        assertEquals(listOf(tri), brokeDown.night("p2").vehiclesBroke)
        val broken = leased.with("p2") {
            it.copy(vehicles = it.vehicles + (tri to it.vehicles.getValue(tri).copy(broken = true)))
        }
        val fixed = broken.act("p2", Action.CallMechanic(tri)).p("p2").vehicles.getValue(tri)
        assertEquals(Vehicle(tri, condition = 100, leased = true, owner = "p1"), fixed)
        // The repair rows stay the owner's.
        assertEquals(Rejection.LeasedVehicle, broken.refused("p2", Action.RepairVehicle(tri)))
        // Raf's tricycle is still his to keep up.
        val raf = world.act("p2", Action.LeaseTricycle()).with("p2") {
            it.copy(vehicles = it.vehicles + (tri to it.vehicles.getValue(tri).copy(broken = true)))
        }
        assertEquals(Rejection.LeasedVehicle, raf.refused("p2", Action.CallMechanic(tri)))
    }

    @Test
    fun endingTheLeaseReturnsItToTheOwnerTheNextMorning() {
        val ended = leased.act("p2", Action.RideVehicle(tri)).act("p2", Action.EndLease)
        assertNull(ended.p("p2").vehicles[tri])
        assertNull(ended.p("p2").lease)
        assertNull(ended.p("p2").riding)
        assertEquals(LeaseEnded(tri, 5, ridden = true, owner = "p1", pesos = 350), ended.p("p2").leaseEnded)
        val waiting = ended.p("p1").leasedOut.single()
        assertEquals(Vehicle(tri, condition = 80, riddenOn = 5), waiting.returned)
        // Not home yet: the owner still can't ride it today.
        assertEquals(Rejection.LeasedOut(tri), ended.refused("p1", Action.RideVehicle(tri)))
        val night = ended.sleepAll()
        // That day is still paid: the boundary to the owner, the fuel by the lessee.
        assertEquals(-350L, night.night("p2").boundary)
        assertEquals(350L, night.night("p1").boundary)
        assertEquals(-ended.fuelPrice(tri), night.night("p2").flows[MoneyFlow.FUEL])
        // Home in the morning with its condition, worn by the day it was ridden.
        val home = night.p("p1")
        assertTrue(home.leasedOut.isEmpty())
        val wear = world.tunables.vehicleSpec(tri)!!.wearPerDay
        assertEquals(80 - wear, home.vehicles.getValue(tri).condition)
        assertEquals(false, home.vehicles.getValue(tri).leased)
        assertNull(home.vehicles.getValue(tri).owner)
        // No boundary the night after.
        val after = night.sleepAll()
        assertEquals(0L, after.night("p2").boundary)
        assertEquals(0L, after.night("p1").boundary)
        assertNull(after.p("p2").leaseEnded)
        // It can be ridden and offered again.
        assertEquals(
            tri,
            night.with("p1") {
                it.copy(clock = Clock.at(9, 0))
            }.act("p1", Action.RideVehicle(tri)).p("p1").riding,
        )
    }

    @Test
    fun aFleetOfUpToThreeAndSparesLeaseFirst() {
        val rich = world.with("p1") { it.copy(cash = 100_000) }
        val two = rich.act("p1", Action.BuyVehicle(tri))
        assertEquals(listOf(Vehicle(tri)), two.p("p1").fleet)
        assertEquals(2, two.p("p1").tricyclesOwned)
        val price = rich.vehiclePrice(tri)
        assertEquals(rich.p("p1").cash - price, two.p("p1").cash)
        val three = two.act("p1", Action.BuyVehicle(tri))
        assertEquals(3, three.p("p1").tricyclesOwned)
        assertEquals(Rejection.FleetFull(3), three.refused("p1", Action.BuyVehicle(tri)))
        // Another kind is still one of each.
        assertNull(three.refused("p1", Action.BuyVehicle(VehicleKind.BICYCLE)))
        // A spare leases first; the one at hand stays to ride.
        val out = two.act("p1", Action.OfferLease(pesosPerDay = 300)).act("p2", Action.LeaseTricycle(fromPlayer = "p1"))
        val owner = out.p("p1")
        assertTrue(owner.fleet.isEmpty())
        assertEquals(Vehicle(tri, condition = 80), owner.vehicles[tri])
        assertEquals(Vehicle(tri, leased = true, owner = "p1"), out.p("p2").vehicles[tri])
        assertEquals(tri, out.act("p1", Action.RideVehicle(tri)).p("p1").riding)
        // Leased-out tricycles count toward the three.
        val full = out.act("p1", Action.BuyVehicle(tri))
        assertEquals(3, full.p("p1").tricyclesOwned)
        assertEquals(Rejection.FleetFull(3), full.refused("p1", Action.BuyVehicle(tri)))
        // A returned tricycle goes to the spares when one is at hand.
        val back = out.act("p2", Action.EndLease).sleepAll()
        assertEquals(listOf(Vehicle(tri)), back.p("p1").fleet)
        // A spare at home can be repaired.
        val worn = back.with("p1") {
            it.copy(
                clock = Clock.at(9, 0),
                vehicles = it.vehicles + (tri to Vehicle(tri)),
                fleet = listOf(Vehicle(tri, condition = 40)),
                cash = 10_000,
            )
        }
        val repaired = worn.act("p1", Action.RepairVehicle(tri))
        assertEquals(100, repaired.p("p1").fleet.single().condition)
    }

    @Test
    fun netWorthCountsTheOwnersFleetNeverTheLessees() {
        val value = world.tunables.vehicleValue(tri)
        val ownerBefore = offered.netWorth("p1")
        val lesseeBefore = offered.netWorth("p2")
        // The errand moves no money: worth unchanged for both, the tricycle still the owner's.
        assertEquals(ownerBefore, leased.netWorth("p1"))
        assertEquals(lesseeBefore, leased.netWorth("p2"))
        assertEquals(value, leased.tunables.vehiclesValue(leased.p("p1")))
        assertEquals(0L, leased.tunables.vehiclesValue(leased.p("p2")))
        // Spares count too.
        val fleet = world.with("p1") { it.copy(fleet = listOf(Vehicle(tri), Vehicle(tri))) }
        assertEquals(3 * value, fleet.tunables.vehiclesValue(fleet.p("p1")))
        // The land tax's property value follows.
        assertEquals(world.propertyValue(world.p("p1")), leased.propertyValue(leased.p("p1")))
    }

    @Test
    fun offlineNothingChangesAndTheSaveKeepsIt() {
        // A neighbour's offer: never (HumansOnly above). Solo worlds have no offers and lease from Raf as before.
        assertTrue(GameState.newSolo(seed = 1, role = Role.FARMER).leaseOffers.isEmpty())
        // Round trip with offers, a fleet, a lease from a player and one leased out.
        val state = leased.with("p1") { it.copy(fleet = listOf(Vehicle(tri, condition = 50))) }
            .act("p1", Action.OfferLease(pesosPerDay = 250))
        val again = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state
        assertEquals(state, again)
        assertEquals(80, SaveCodec.CURRENT_VERSION)
        // A version 78 save: none of it; it loads at the defaults.
        val plain = GameState.newFarmer(seed = 1)
        val v78 = SaveCodec.encode(plain).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":78")
            .replace(",\"leaseOffers\":[]", "")
            .replace(",\"fleet\":[]", "")
            .replace(",\"leasedOut\":[]", "")
            .replace(Regex(",\"boundaryMinPesos\":\\d+"), "")
            .replace(Regex(",\"boundaryMaxPesos\":\\d+"), "")
            .replace(Regex(",\"fleetMax\":\\d+"), "")
        assertTrue("leaseOffers" !in v78 && "fleetMax" !in v78)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v78))
        assertEquals(78, loaded.fromVersion)
        assertEquals(plain, loaded.state)
        assertEquals(VehicleTunables(), loaded.state.tunables.government.town.vehicles)
    }
}
