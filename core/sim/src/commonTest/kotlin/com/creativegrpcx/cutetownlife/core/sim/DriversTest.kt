package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-1012: hired drivers for the tricycle and the jeepney. */
class DriversTest {
    private fun GameState.p(id: String = SOLO_PLAYER_ID): Player = players.first { it.id == id }

    private fun GameState.with(id: String = SOLO_PLAYER_ID, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = SOLO_PLAYER_ID): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id: $action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = SOLO_PLAYER_ID): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.night(): PlayerNight = assertNotNull(lastNight).players.single {
        it.playerId == SOLO_PLAYER_ID
    }

    /** Day 5 (no payday, no season's first night, no event in a first season), clear, no storms, Town, 09:00. */
    private val base = GameState.newFarmer(seed = 1)
        .let { it.copy(tunables = it.tunables.copy(stormTenthsPerSeason = emptyMap())) }
        .copy(date = GameDate(5), townLevel = TownLevel.TOWN, weather = Weather.CLEAR)
        .with { it.copy(clock = Clock.at(9, 0), cash = 2_000) }

    /** An owner of a tricycle with its franchise and a license. */
    private val tricycleOwner = base.with {
        it.copy(
            vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE)),
            franchise = Franchise(sinceDay = 1),
            license = License(sinceDay = 1),
        )
    }

    /** An owner of a jeepney with the route franchise and the professional license. */
    private val jeepneyOwner = base.with {
        it.copy(
            vehicles = mapOf(VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY)),
            routeFranchise = Franchise(sinceDay = 1),
            license = License(sinceDay = 1, professional = true),
        )
    }

    /** [kind]'s driver hired yesterday: at work today. */
    private fun GameState.driving(kind: VehicleKind) =
        with { it.copy(driver = HiredDriver(kind, since = date.day - 1)) }

    @Test
    fun hiringAndFiringNoClockNoPlace() {
        val hired = tricycleOwner.act(Action.HireDriver(VehicleKind.TRICYCLE))
        val p = hired.p()
        assertEquals(HiredDriver(VehicleKind.TRICYCLE, since = 5), p.driver)
        assertEquals(tricycleOwner.p().clock, p.clock)
        assertEquals(tricycleOwner.p().cash, p.cash, "nothing paid now")
        // Anywhere: at the quarry too.
        assertNull(
            tricycleOwner.with { it.copy(mining = it.mining.copy(atQuarry = true)) }
                .refused(Action.HireDriver(VehicleKind.TRICYCLE)),
        )
        val jeepney = jeepneyOwner.act(Action.HireDriver(VehicleKind.JEEPNEY))
        assertEquals(VehicleKind.JEEPNEY, jeepney.p().driver?.kind)
        val fired = hired.act(Action.FireDriver)
        assertNull(fired.p().driver)
        assertEquals(hired.p().clock, fired.p().clock)
    }

    @Test
    fun theHireAndFireRefusals() {
        assertEquals(Rejection.NoDriver, tricycleOwner.refused(Action.FireDriver))
        assertEquals(Rejection.NoVehicle, base.refused(Action.HireDriver(VehicleKind.TRICYCLE)))
        assertEquals(Rejection.NoVehicle, base.refused(Action.HireDriver(VehicleKind.JEEPNEY)))
        // A jeepney on order isn't there yet.
        assertEquals(
            Rejection.NoVehicle,
            base.with { it.copy(vehicleOrder = VehicleOrder(VehicleKind.JEEPNEY, 4), routeFranchise = Franchise(1)) }
                .refused(Action.HireDriver(VehicleKind.JEEPNEY)),
        )
        assertEquals(
            Rejection.NoDriverFor(VehicleKind.BICYCLE),
            base.with { it.copy(vehicles = mapOf(VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE))) }
                .refused(Action.HireDriver(VehicleKind.BICYCLE)),
        )
        assertEquals(
            Rejection.NeedsFranchise,
            tricycleOwner.with { it.copy(franchise = null) }.refused(Action.HireDriver(VehicleKind.TRICYCLE)),
        )
        // The tricycle franchise isn't the route franchise.
        assertEquals(
            Rejection.NeedsRouteFranchise,
            jeepneyOwner.with { it.copy(routeFranchise = null, franchise = Franchise(1)) }
                .refused(Action.HireDriver(VehicleKind.JEEPNEY)),
        )
        assertEquals(
            Rejection.LeasedVehicle,
            tricycleOwner.with {
                it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, leased = true)))
            }.refused(Action.HireDriver(VehicleKind.TRICYCLE)),
        )
        // One driver a player.
        val both = tricycleOwner.with {
            it.copy(
                vehicles = it.vehicles + (VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY)),
                routeFranchise = Franchise(1),
            )
        }.act(Action.HireDriver(VehicleKind.TRICYCLE))
        assertEquals(Rejection.DriverHired, both.refused(Action.HireDriver(VehicleKind.JEEPNEY)))
        assertEquals(Rejection.DriverHired, both.refused(Action.HireDriver(VehicleKind.TRICYCLE)))
        // AI neighbours never hire one.
        val neighbour = tricycleOwner.with { it.copy(human = false) }
        assertEquals(Rejection.HumansOnly, neighbour.refused(Action.HireDriver(VehicleKind.TRICYCLE)))
    }

    @Test
    fun theVehicleIsOutWithTheDriverFromTheNextDay() {
        // The day of hiring the vehicle is still the owner's, and the driver doesn't work that night.
        val hired = tricycleOwner.act(Action.HireDriver(VehicleKind.TRICYCLE))
        val rode = hired.act(Action.RideVehicle(VehicleKind.TRICYCLE)).act(Action.RideVehicle(null))
        val first = rode.act(Action.Sleep)
        assertNull(first.night().driver)
        assertNull(first.night().flows[MoneyFlow.HELPER_WAGES])
        // From the next day it is out: no riding it, no quarry trip by it, no terminal line.
        val out = tricycleOwner.driving(VehicleKind.TRICYCLE)
        assertEquals(VehicleKind.TRICYCLE, out.p().withDriver(out.date.day))
        assertEquals(
            Rejection.WithDriver(VehicleKind.TRICYCLE),
            out.refused(Action.RideVehicle(VehicleKind.TRICYCLE)),
        )
        assertEquals(Rejection.WithDriver(VehicleKind.TRICYCLE), out.tripBy(out.p(), VehicleKind.TRICYCLE).second)
        assertEquals(Rejection.NotOnTricycle, out.refused(Action.JoinTerminal(TERMINAL_PLACE)))
        // Another vehicle is still the owner's.
        val bicycle = out.with {
            it.copy(vehicles = it.vehicles + (VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE)))
        }
        assertNull(bicycle.refused(Action.RideVehicle(VehicleKind.BICYCLE)))
        // Fired, it is the owner's again at once.
        assertNull(out.act(Action.FireDriver).refused(Action.RideVehicle(VehicleKind.TRICYCLE)))
    }

    @Test
    fun theTricycleDriversDay() {
        val slept = tricycleOwner.driving(VehicleKind.TRICYCLE).act(Action.Sleep)
        val night = slept.night()
        val fare = tricycleOwner.villageFare()
        assertEquals(15L, fare)
        assertEquals(DriverNight(VehicleKind.TRICYCLE, rides = 8, fares = 8 * fare, wage = 250), night.driver)
        assertEquals(-250L, night.flows[MoneyFlow.HELPER_WAGES])
        assertEquals(120L, night.flows[MoneyFlow.FARES_EARNED])
        // A ridden day: fuel tonight, wear 3, and the driver works on.
        assertEquals(30L, night.fuel)
        assertEquals(-30L, night.flows[MoneyFlow.FUEL])
        assertEquals(97, slept.p().vehicles.getValue(VehicleKind.TRICYCLE).condition)
        assertEquals(VehicleKind.TRICYCLE, slept.p().driver?.kind)
        // No XP for the driver's work.
        assertEquals(tricycleOwner.p().skillMilliXp, slept.p().skillMilliXp)
        // The wage is inflated.
        assertEquals(275L, tricycleOwner.copy(priceIndexPermille = 1_100).driverWage())
    }

    @Test
    fun theJeepneyDriverDrivesEveryTripNobodyDrove() {
        // Another player drove the 09:00 trip today.
        val other = Player(id = "p2", name = "P2", cash = 0, tripsToday = listOf(9))
        val evening = jeepneyOwner.driving(VehicleKind.JEEPNEY).let { it.copy(players = it.players + other) }
        val worked = evening.driversAtWork()
        val night = assertNotNull(worked.nights[SOLO_PLAYER_ID])
        assertEquals(listOf(6, 12, 15, 18), night.trips)
        val riders = night.trips.sumOf {
            evening.jeepneyRiders(it, JeepneyLeg.OUT) +
                evening.jeepneyRiders(it, JeepneyLeg.BACK)
        }
        assertEquals(riders * evening.jeepneyFare(), night.fares)
        assertEquals(250L, night.wage)
        val p = worked.state.p()
        assertEquals(jeepneyOwner.p().cash - 250 + night.fares, p.cash)
        assertEquals(5, p.vehicles.getValue(VehicleKind.JEEPNEY).riddenOn)
        assertEquals(listOf(6, 12, 15, 18), p.tripsToday)
        // Through the night: fuel ₱80, wear 3.
        val slept = jeepneyOwner.driving(VehicleKind.JEEPNEY).act(Action.Sleep)
        assertEquals(80L, slept.night().fuel)
        assertEquals(97, slept.p().vehicles.getValue(VehicleKind.JEEPNEY).condition)
        assertEquals(listOf(6, 9, 12, 15, 18), slept.night().driver?.trips)
        assertTrue(slept.p().tripsToday.isEmpty(), "cleared in the morning")
    }

    @Test
    fun noJeepneyTripsOnATyphoonDayAndNothingWhenBroken() {
        val typhoon = jeepneyOwner.driving(VehicleKind.JEEPNEY)
            .copy(stormToday = Storm(StormStrength.TYPHOON, jeepneyOwner.date, jeepneyOwner.date, cropLossPercent = 10))
        val stormy = assertNotNull(typhoon.driversAtWork().nights[SOLO_PLAYER_ID])
        assertEquals(DriverNight(VehicleKind.JEEPNEY, wage = 250), stormy)
        assertNull(typhoon.driversAtWork().state.p().vehicles.getValue(VehicleKind.JEEPNEY).riddenOn, "no fuel or wear")
        // A broken-down tricycle: the wage is paid, but no rides, no fuel, no wear.
        val broken = tricycleOwner.driving(VehicleKind.TRICYCLE)
            .with {
                it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, 40, broken = true)))
            }
            .act(Action.Sleep)
        assertEquals(DriverNight(VehicleKind.TRICYCLE, wage = 250), broken.night().driver)
        assertEquals(0L, broken.night().fuel)
        assertEquals(40, broken.p().vehicles.getValue(VehicleKind.TRICYCLE).condition)
    }

    @Test
    fun theWageFirstAndTheDriverStopsWhenCashIsShort() {
        val short = tricycleOwner.driving(VehicleKind.TRICYCLE).with { it.copy(cash = 249) }.act(Action.Sleep)
        val night = short.night()
        assertEquals(DriverNight(VehicleKind.TRICYCLE, stopped = DriverStopped.NO_MONEY), night.driver)
        assertNull(night.flows[MoneyFlow.FARES_EARNED])
        assertNull(night.flows[MoneyFlow.HELPER_WAGES])
        assertEquals(0L, night.fuel)
        assertNull(short.p().driver)
        assertEquals(100, short.p().vehicles.getValue(VehicleKind.TRICYCLE).condition)
        val notice = short.p().inbox.single { it.kind == NoticeKind.DRIVER_STOPPED }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("TRICYCLE", "5"), notice.args)
        // Exactly the wage is enough.
        assertEquals(
            250L,
            tricycleOwner.driving(VehicleKind.TRICYCLE).with { it.copy(cash = 250) }.act(Action.Sleep).night()
                .driver?.wage,
        )
    }

    @Test
    fun anAwayPlayersDriverWorksUntilTheHold() {
        val t = tricycleOwner.tunables.helpers
        // Away 7 nights (tonight the 7th): the driver works, with the helpers or without.
        val seventh = tricycleOwner.driving(VehicleKind.TRICYCLE)
            .with { it.copy(away = AwaySince(5 - t.maxAwayDays + 1)) }
        assertEquals(8, seventh.driversAtWork().nights[SOLO_PLAYER_ID]?.rides)
        // The 8th away night: on hold, the driver stops with a note and nothing happens.
        val eighth = tricycleOwner.driving(VehicleKind.TRICYCLE).with { it.copy(away = AwaySince(5 - t.maxAwayDays)) }
        val held = eighth.driversAtWork()
        assertEquals(
            DriverNight(VehicleKind.TRICYCLE, stopped = DriverStopped.AWAY_TOO_LONG),
            held.nights[SOLO_PLAYER_ID],
        )
        assertEquals(listOf(DriverStop(SOLO_PLAYER_ID, listOf("TRICYCLE", "7 days"))), held.stops)
        assertNull(held.state.p().driver)
        assertEquals(eighth.p().cash, held.state.p().cash)
    }

    @Test
    fun brainsNeverHireSoNothingRunsWithoutADriver() {
        val slept = tricycleOwner.act(Action.Sleep)
        assertNull(slept.night().driver)
        assertTrue(tricycleOwner.driversAtWork().nights.isEmpty())
    }

    @Test
    fun theMigrationAndARoundTrip() {
        val state = tricycleOwner.act(Action.HireDriver(VehicleKind.TRICYCLE))
        val again = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state
        assertEquals(state, again)
        assertEquals(91, SaveCodec.CURRENT_VERSION)
        // A version 77 save: no driver, no driver numbers; they load at their defaults.
        val plain = GameState.newFarmer(seed = 1)
        val text = SaveCodec.encode(plain)
        val v77 = text.replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":77")
            .replace(",\"driver\":null", "")
            .replace(Regex(",\"driver\":\\{[^}]*\\}"), "")
        assertTrue("\"driver\"" !in v77)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v77))
        assertEquals(77, loaded.fromVersion)
        assertEquals(plain, loaded.state)
        assertEquals(DriverTunables(), loaded.state.tunables.drivers)
    }
}
