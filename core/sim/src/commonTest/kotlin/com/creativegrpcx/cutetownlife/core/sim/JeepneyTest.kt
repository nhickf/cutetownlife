package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-1011: the jeepney route franchise and its trips. */
class JeepneyTest {
    private fun GameState.p(id: String = SOLO_PLAYER_ID): Player = players.first { it.id == id }

    private fun GameState.with(id: String = SOLO_PLAYER_ID, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.acted(action: Action, id: String = SOLO_PLAYER_ID): Outcome {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id: $action")
        return outcome
    }

    private fun GameState.act(action: Action, id: String = SOLO_PLAYER_ID): GameState = acted(action, id).state

    private fun GameState.refused(action: Action, id: String = SOLO_PLAYER_ID): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun Player.labor(): Long = skillMilliXp[Skill.LABOR] ?: 0L

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    private val drive = Action.DriveJeepneyTrip(TERMINAL_PLACE)

    /** A Town farmer at the Village Hall at 09:00 with cash and a jeepney, on a clear day that isn't a payday. */
    private val atHall = GameState.newFarmer(
        seed = 1,
    ).noStorms().copy(townLevel = TownLevel.TOWN, weather = Weather.CLEAR)
        .with {
            it.copy(
                clock = Clock.at(9, 0),
                cash = 6_000,
                vehicles = it.vehicles + (VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY)),
            )
        }

    /** The driver: on the jeepney, the professional license and the route franchise, at [clock]. */
    private fun Player.driver(clock: Clock = Clock.at(6, 0)) = copy(
        clock = clock,
        license = License(sinceDay = 1, professional = true),
        routeFranchise = Franchise(sinceDay = 1),
        vehicles = vehicles + (VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY, riddenOn = 1)),
        riding = VehicleKind.JEEPNEY,
    )

    private val driver = atHall.with { it.driver() }

    @Test
    fun theRouteFranchiseAtTheHall() {
        val bought = atHall.act(Action.BuyRouteFranchise)
        val p = bought.p()
        assertEquals(Franchise(sinceDay = atHall.date.day), p.routeFranchise)
        assertNull(p.franchise, "the tricycle franchise is another")
        assertEquals(6_000 - 5_000L, p.cash)
        assertEquals(-5_000L, p.flowsToday[MoneyFlow.PERMITS])
        assertEquals(atHall.p().clock + atHall.tunables.errandCost.minutes, p.clock)
        assertEquals(5_500L, atHall.copy(priceIndexPermille = 1_100).routeFranchisePrice())
        // At night the fee goes into the fund's permits line.
        val line = { s: GameState -> s.fundBook.thisSeason.lines[FundLine.PERMITS] ?: 0L }
        val tonight = bought.act(Action.Sleep)
        val without = atHall.with { it.copy(clock = bought.p().clock) }.act(Action.Sleep)
        assertEquals(5_000L, line(tonight) - line(without))
    }

    @Test
    fun theRouteFranchisesRefusals() {
        val hall = atHall.tunables.government
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            atHall.with { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(Action.BuyRouteFranchise),
        )
        assertEquals(
            Rejection.HallClosed(hall.hallOpens, hall.hallCloses),
            atHall.with { it.copy(clock = Clock.at(7, 0)) }.refused(Action.BuyRouteFranchise),
        )
        assertEquals(Rejection.NotTown, atHall.copy(townLevel = TownLevel.VILLAGE).refused(Action.BuyRouteFranchise))
        assertNull(atHall.copy(townLevel = TownLevel.CITY).routeFranchiseRefusal(SOLO_PLAYER_ID))
        val noJeepney = atHall.with { it.copy(vehicles = emptyMap()) }
        assertEquals(Rejection.NoVehicle, noJeepney.refused(Action.BuyRouteFranchise))
        // A jeepney on order isn't there yet; another vehicle isn't a jeepney.
        assertEquals(
            Rejection.NoVehicle,
            noJeepney.with { it.copy(vehicleOrder = VehicleOrder(VehicleKind.JEEPNEY, 1)) }
                .refused(Action.BuyRouteFranchise),
        )
        assertEquals(
            Rejection.NoVehicle,
            noJeepney.with { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE))) }
                .refused(Action.BuyRouteFranchise),
        )
        assertEquals(
            Rejection.AlreadyRouteFranchised,
            atHall.act(Action.BuyRouteFranchise).refused(Action.BuyRouteFranchise),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 5_000, available = 4_999),
            atHall.with { it.copy(cash = 4_999) }.refused(Action.BuyRouteFranchise),
        )
    }

    @Test
    fun theSeasonFeeOnEachSeasonsFirstNightNotTheDayItWasBought() {
        // Day 29 is the second season's first day.
        val firstDay = atHall.copy(date = GameDate(29))
        assertEquals(1, firstDay.date.dayOfSeason)
        val held = firstDay.with { it.copy(routeFranchise = Franchise(sinceDay = 5)) }
        val permits = { s: GameState -> assertNotNull(s.lastNight).players.single().flows[MoneyFlow.PERMITS] ?: 0L }
        assertEquals(-500L, permits(held.act(Action.Sleep)) - permits(firstDay.act(Action.Sleep)))
        assertEquals(550L, held.copy(priceIndexPermille = 1_100).routeFranchiseFeeTonight(held.p()))
        // Bought today: no fee tonight.
        val boughtToday = firstDay.act(Action.BuyRouteFranchise)
        assertEquals(0L, boughtToday.routeFranchiseFeeTonight(boughtToday.p()))
        // Another day of the season: none.
        val later = atHall.copy(date = GameDate(30)).with { it.copy(routeFranchise = Franchise(sinceDay = 5)) }
        assertEquals(0L, later.routeFranchiseFeeTonight(later.p()))
        // Short cash becomes debt.
        val broke = held.with { it.copy(cash = 0) }.act(Action.Sleep).p()
        val brokeWithout = firstDay.with { it.copy(cash = 0) }.act(Action.Sleep).p()
        assertEquals(500L, broke.debt - brokeWithout.debt)
    }

    @Test
    fun theTripsRefusals() {
        assertNull(driver.jeepneyTripRefusal(SOLO_PLAYER_ID))
        assertEquals(Rejection.NotHere(TERMINAL_PLACE), driver.refused(Action.DriveJeepneyTrip("plaza")))
        assertEquals(
            Rejection.NotHere(TERMINAL_PLACE),
            driver.with { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(drive),
        )
        assertEquals(
            Rejection.NoVehicle,
            driver.with { it.copy(vehicles = emptyMap(), riding = null) }.refused(drive),
        )
        assertEquals(Rejection.NotOnJeepney, driver.with { it.copy(riding = null) }.refused(drive))
        assertEquals(
            Rejection.NotOnJeepney,
            driver.with {
                it.copy(
                    vehicles = it.vehicles + (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE)),
                    riding = VehicleKind.TRICYCLE,
                )
            }.refused(drive),
        )
        assertEquals(
            Rejection.Broken(VehicleKind.JEEPNEY),
            driver.with {
                it.copy(vehicles = it.vehicles + (VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY, broken = true)))
            }.refused(drive),
        )
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.JEEPNEY),
            driver.with { it.copy(license = License(sinceDay = 1)) }.refused(drive),
        )
        assertEquals(
            Rejection.NeedsLicense(VehicleKind.JEEPNEY),
            driver.with { it.copy(license = null) }.refused(drive),
        )
        assertEquals(Rejection.NeedsRouteFranchise, driver.with { it.copy(routeFranchise = null) }.refused(drive))
        // A tricycle franchise isn't the route's.
        assertEquals(
            Rejection.NeedsRouteFranchise,
            driver.with { it.copy(routeFranchise = null, franchise = Franchise(sinceDay = 1)) }.refused(drive),
        )
    }

    @Test
    fun aTripBoardsInTheFirst15MinutesOfItsHour() {
        assertEquals(listOf(6, 9, 12, 15, 18), driver.tunables.jeepney.jeepneyTripHours)
        val at = { clock: Clock -> driver.with { it.copy(clock = clock) } }
        assertNull(at(Clock.at(6, 0)).refused(drive))
        assertNull(at(Clock.at(6, 14)).refused(drive))
        assertEquals(Rejection.NoTripNow(Clock.at(9, 0)), at(Clock.at(6, 15)).refused(drive))
        assertEquals(Rejection.NoTripNow(Clock.at(6, 0)), at(Clock.at(5, 0)).refused(drive))
        assertEquals(Rejection.NoTripNow(Clock.at(12, 0)), at(Clock.at(10, 30)).refused(drive))
        listOf(9, 12, 15, 18).forEach { assertNull(at(Clock.at(it, 5)).refused(drive), "$it:05") }
        assertEquals(Rejection.NoTripNow(Clock.at(18, 0)), at(Clock.at(17, 59)).refused(drive))
        // After the last trip has left: none today.
        assertEquals(Rejection.NoTripNow(null), at(Clock.at(18, 15)).refused(drive))
        assertEquals(Rejection.NoTripNow(null), at(Clock.at(23, 0)).refused(drive))
    }

    @Test
    fun noTripsOnATyphoonOrSuperTyphoonDay() {
        fun storm(strength: StormStrength) =
            driver.copy(stormToday = Storm(strength, driver.date, driver.date, cropLossPercent = 10))
        assertEquals(Rejection.StormDay, storm(StormStrength.TYPHOON).refused(drive))
        assertEquals(Rejection.StormDay, storm(StormStrength.SUPER_TYPHOON).refused(drive))
        // A plain storm or rain doesn't stop it.
        assertNull(storm(StormStrength.STORM).refused(drive))
        assertNull(driver.copy(weather = Weather.RAIN).refused(drive))
    }

    @Test
    fun aTripPaysEachRidersFareBothWaysMovesTheClockAndGivesLaborXp() {
        val before = driver.p()
        val outcome = driver.acted(drive)
        val p = outcome.state.p()
        val trip = assertNotNull(outcome.jeepneyTrip)
        assertEquals(6, trip.hour)
        assertEquals(driver.jeepneyRiders(6, JeepneyLeg.OUT), trip.out)
        assertEquals(driver.jeepneyRiders(6, JeepneyLeg.BACK), trip.back)
        assertEquals(30L, driver.jeepneyFare())
        assertEquals(30L, driver.routeFare(Route.CITY))
        assertEquals((trip.out + trip.back) * 30L, trip.pesos)
        assertEquals(before.cash + trip.pesos, p.cash)
        assertEquals(trip.pesos, p.flowsToday[MoneyFlow.FARES_EARNED])
        // The round trip: 120 minutes, no stamina; back at the stop, still on the jeepney.
        assertEquals(Clock.at(8, 0), p.clock)
        assertEquals(before.stamina, p.stamina)
        assertEquals(VehicleKind.JEEPNEY, p.riding)
        // 20 Labor XP (a farmer's core skill is Farming, so no bonus); a worker gets +25%.
        assertEquals(20_000L, p.labor() - before.labor())
        assertEquals(Skill.LABOR, XpAction.DRIVE.skill)
        val worker = driver.with { it.copy(role = Role.WORKER) }
        assertEquals(25_000L, worker.act(drive).p().labor() - worker.p().labor())
        assertEquals(listOf(6), p.tripsToday)
        // Inflation raises the fare.
        val inflated = driver.copy(priceIndexPermille = 1_100).acted(drive)
        assertEquals((trip.out + trip.back) * 33L, assertNotNull(inflated.jeepneyTrip).pesos)
        // Other actions carry no trip.
        assertNull(driver.acted(Action.Wait(10)).jeepneyTrip)
    }

    @Test
    fun oneJeepneyATripAndEachTripOnceADay() {
        val two = driver.copy(players = driver.players + Player(id = "p2", name = "Mara", cash = 500).driver())
        val driven = two.act(drive)
        // Back at 08:00 the 06:00 trip has left; p2 at 06:05 finds it taken.
        assertEquals(Rejection.TripDone(6), driven.with("p2") { it.copy(clock = Clock.at(6, 5)) }.refused(drive, "p2"))
        assertEquals(setOf(6), driven.jeepneyTripsDriven())
        // The 09:00 trip is free for either.
        val nine = driven.with("p2") { it.copy(clock = Clock.at(9, 0)) }
        val p2Drove = nine.act(drive, "p2")
        assertEquals(setOf(6, 9), p2Drove.jeepneyTripsDriven())
        assertEquals(
            Rejection.TripDone(9),
            p2Drove.with { it.copy(clock = Clock.at(9, 10)) }.refused(drive),
        )
        // The night clears the day's trips.
        val morning = p2Drove.act(Action.Sleep).act(Action.Sleep, "p2")
        assertNotEquals(driver.date, morning.date)
        assertTrue(morning.players.all { it.tripsToday.isEmpty() })
        assertEquals(emptySet(), morning.jeepneyTripsDriven())
    }

    @Test
    fun fiveTripsADay() {
        var s = driver
        listOf(6, 9, 12, 15, 18).forEach { hour ->
            s = s.with { it.copy(clock = Clock.at(hour, 0)) }.act(drive)
        }
        assertEquals(listOf(6, 9, 12, 15, 18), s.p().tripsToday)
        assertEquals(Clock.at(20, 0), s.p().clock)
    }

    @Test
    fun ridersAreStablePerSeedDayHourAndLegWithTheirModifiers() {
        val s = driver
        assertEquals(s.jeepneyRiders(9, JeepneyLeg.OUT), s.jeepneyRiders(9, JeepneyLeg.OUT))
        // Nothing anyone does moves them.
        assertEquals(s.jeepneyRiders(9, JeepneyLeg.OUT), s.act(Action.Wait(30)).jeepneyRiders(9, JeepneyLeg.OUT))
        // Each hour, leg, day and seed rolls its own (over all the trip hours, some differ).
        val day = { st: GameState ->
            JeepneyLeg.entries.flatMap { leg -> (6..18 step 3).map { st.jeepneyRiders(it, leg) } }
        }
        assertNotEquals(day(s), day(s.copy(date = GameDate(2))))
        assertNotEquals(day(s), day(s.copy(worldSeed = s.worldSeed + 1)))
        val outs = (6..18 step 3).map { s.jeepneyRiders(it, JeepneyLeg.OUT) }
        val backs = (6..18 step 3).map { s.jeepneyRiders(it, JeepneyLeg.BACK) }
        assertNotEquals(outs, backs)
        // The base: 6 ± 2 off-peak; +4 at 06:00 and 18:00.
        val seeds = (1..40).map { s.copy(worldSeed = it) }
        val offPeak = seeds.map { it.jeepneyRiders(12, JeepneyLeg.OUT) }
        assertTrue(offPeak.all { it in 4..8 }, "$offPeak")
        assertEquals((4..8).toSet(), offPeak.toSet(), "every roll of the spread shows up")
        seeds.forEach { st ->
            JeepneyLeg.entries.forEach { leg ->
                val base = (st.jeepneyRiders(9, leg))
                assertTrue(base in 4..8)
            }
        }
        // Peak hours, paydays and other humans add to the same roll.
        fun extra(changed: GameState, hour: Int, base: GameState = s) =
            JeepneyLeg.entries.map { changed.jeepneyRiders(hour, it) - base.jeepneyRiders(hour, it) }
        val peak = s.copy(tunables = s.tunables.withJeepney { it.copy(jeepneyPeakHours = emptyList()) })
        assertEquals(listOf(4, 4), extra(s, 6, base = peak))
        assertEquals(listOf(4, 4), extra(s, 18, base = peak))
        assertEquals(listOf(0, 0), extra(s, 12, base = peak))
        val payday = s.copy(date = GameDate(15))
        assertTrue(payday.date.isPayday)
        val notPayday = payday.copy(tunables = payday.tunables.withJeepney { it.copy(jeepneyPaydayExtra = 0) })
        assertEquals(listOf(3, 3), extra(payday, 12, base = notPayday))
        val three = s.copy(
            players =
                s.players + Player(id = "p2", name = "Mara", cash = 0) + Player(id = "p3", name = "Jun", cash = 0),
        )
        assertEquals(listOf(4, 4), extra(three, 12))
        // An AI neighbour isn't a human.
        val neighbour = s.copy(players = s.players + Player(id = "p2", name = "Ben", cash = 0, human = false))
        assertEquals(listOf(0, 0), extra(neighbour, 12))
        // Capped at 16 seats.
        val crowded = payday.copy(
            players = payday.players + (2..6).map { Player(id = "p$it", name = "P$it", cash = 0) },
        )
        JeepneyLeg.entries.forEach { assertEquals(16, crowded.jeepneyRiders(6, it)) }
    }

    @Test
    fun theMigrationAndARoundTrip() {
        val state = driver.with { it.copy(clock = Clock.at(9, 0)) }.act(drive)
        val again = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state
        assertEquals(state, again)
        assertEquals(83, SaveCodec.CURRENT_VERSION)
        // A version 76 save: no route franchise, no trips today, no jeepney numbers; they load at their defaults.
        val plain = GameState.newFarmer(seed = 1)
        val text = SaveCodec.encode(plain)
        val v76 = text.replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":76")
            .replace(",\"routeFranchise\":null", "")
            .replace(",\"tripsToday\":[]", "")
            .replace(Regex(",\"jeepney\":\\{[^}]*\\}"), "")
        assertTrue("\"routeFranchise\"" !in v76 && "\"tripsToday\"" !in v76 && "\"jeepney\"" !in v76)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v76))
        assertEquals(76, loaded.fromVersion)
        assertEquals(plain, loaded.state)
        assertEquals(JeepneyTunables(), loaded.state.tunables.jeepney)
    }

    /**
     * The payback note the ticket asks for (D-1503: a tycoon path, not a quick win): the jeepney and the route franchise
     * against every trip of a clear day that isn't a payday, driven alone.
     */
    @Test
    fun paybackOfTheJeepneyAndTheRoute() {
        val days = (1..28).map { d -> driver.copy(date = GameDate(d)).copy(weather = Weather.CLEAR) }
        val tripsADay = driver.tunables.jeepney.jeepneyTripHours
        val fares = days.map { s ->
            tripsADay.sumOf { h -> JeepneyLeg.entries.sumOf { s.jeepneyRiders(h, it) } } * s.jeepneyFare()
        }
        val mean = fares.sum() / fares.size
        val fuel = driver.fuelPrice(VehicleKind.JEEPNEY)
        val seasonFee = driver.routeFranchiseSeasonPrice()
        val net = mean - fuel - seasonFee / 28
        val cost = driver.vehiclePrice(VehicleKind.JEEPNEY) + driver.routeFranchisePrice() + driver.proLicensePrice()
        println(
            "CTL-1011 payback: a day's 5 trips earn ₱$mean on average (₱${fares.min()}..₱${fares.max()}), " +
                "fuel ₱$fuel, the season fee ₱$seasonFee; net ₱$net a day; jeepney + route + pro test ₱$cost " +
                "pays back in ${(cost + net - 1) / net} days of every trip (10 h a day on the road)",
        )
        assertEquals(80L, fuel)
        assertTrue(cost / net >= 28, "a season or more")
    }
}

private fun Tunables.withJeepney(change: (JeepneyTunables) -> JeepneyTunables): Tunables {
    val vehicles = government.town.vehicles
    return copy(
        government = government.copy(
            town = government.town.copy(vehicles = vehicles.copy(jeepney = change(vehicles.jeepney))),
        ),
    )
}
