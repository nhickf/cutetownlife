package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-1008: the tricycle franchise, the terminal line and its passengers. */
class TransportTest {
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

    private fun Player.labor(): Long = skillMilliXp[Skill.LABOR] ?: 0L

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    /** A farmer at the Village Hall at 09:00 with cash. */
    private val atHall = GameState.newFarmer(seed = 1).noStorms().with { it.copy(clock = Clock.at(9, 0), cash = 3_000) }

    /** A licensed driver with a franchise, on their tricycle, at [clock]. */
    private fun Player.driver(clock: Clock = Clock.at(6, 0)) = copy(
        clock = clock,
        license = License(sinceDay = 1),
        franchise = Franchise(sinceDay = 1),
        vehicles = vehicles + (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, riddenOn = 1)),
        riding = VehicleKind.TRICYCLE,
    )

    /** Two drivers, p1 and p2, on a clear day that isn't a payday, at 06:00. */
    private val drivers: GameState = GameState.newFarmer(seed = 1).noStorms().let { s ->
        s.copy(players = s.players + Player(id = "p2", name = "Mara", cash = 500))
    }.copy(weather = Weather.CLEAR).with { it.driver() }.with("p2") { it.driver() }

    @Test
    fun theFranchiseAtTheHall() {
        val bought = atHall.act(Action.BuyFranchise)
        val p = bought.p()
        assertEquals(Franchise(sinceDay = atHall.date.day), p.franchise)
        assertEquals(3_000 - 1_500L, p.cash)
        assertEquals(-1_500L, p.flowsToday[MoneyFlow.PERMITS])
        assertEquals(atHall.p().clock + atHall.tunables.errandCost.minutes, p.clock)
        assertEquals(Rejection.AlreadyFranchised, bought.refused(Action.BuyFranchise))
        val hall = atHall.tunables.government
        assertEquals(
            Rejection.HallClosed(hall.hallOpens, hall.hallCloses),
            atHall.with { it.copy(clock = Clock.at(7, 0)) }.refused(Action.BuyFranchise),
        )
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            atHall.with { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(Action.BuyFranchise),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 1_500, available = 1_499),
            atHall.with { it.copy(cash = 1_499) }.refused(Action.BuyFranchise),
        )
        assertEquals(1_650L, atHall.copy(priceIndexPermille = 1_100).franchisePrice())
        // At night the fee goes into the fund's permits line.
        val line = { s: GameState -> s.fundBook.thisSeason.lines[FundLine.PERMITS] ?: 0L }
        val tonight = bought.act(Action.Sleep)
        val without = atHall.with { it.copy(clock = bought.p().clock) }.act(Action.Sleep)
        assertEquals(1_500L, line(tonight) - line(without))
    }

    @Test
    fun theSeasonFeeOnEachSeasonsFirstNightNotTheDayItWasBought() {
        // Day 29 is the second season's first day.
        val firstDay = atHall.copy(date = GameDate(29))
        assertEquals(1, firstDay.date.dayOfSeason)
        val held = firstDay.with { it.copy(franchise = Franchise(sinceDay = 5)) }
        val permits = { s: GameState -> assertNotNull(s.lastNight).players.single().flows[MoneyFlow.PERMITS] ?: 0L }
        assertEquals(-150L, permits(held.act(Action.Sleep)) - permits(firstDay.act(Action.Sleep)))
        // Bought today: no fee tonight.
        val boughtToday = firstDay.act(Action.BuyFranchise)
        assertEquals(0L, boughtToday.franchiseFeeTonight(boughtToday.p()))
        // Another day of the season: none.
        val later = atHall.copy(date = GameDate(30)).with { it.copy(franchise = Franchise(sinceDay = 5)) }
        assertEquals(0L, later.franchiseFeeTonight(later.p()))
        // Short cash becomes debt.
        val broke = held.with { it.copy(cash = 0) }.act(Action.Sleep).p()
        val brokeWithout = firstDay.with { it.copy(cash = 0) }.act(Action.Sleep).p()
        assertEquals(150L, broke.debt - brokeWithout.debt)
    }

    @Test
    fun joiningTheLineAndItsOrder() {
        val joined = drivers.act(Action.JoinTerminal(TERMINAL_PLACE), "p2").act(Action.JoinTerminal(TERMINAL_PLACE))
        assertEquals(listOf("p2", "p1"), joined.terminal.line)
        assertEquals(1, joined.placeInLine("p2"))
        assertEquals(2, joined.placeInLine(SOLO_PLAYER_ID))
        assertEquals(drivers.p().clock, joined.p().clock)
        assertEquals(Rejection.AlreadyInLine, joined.refused(Action.JoinTerminal(TERMINAL_PLACE)))
        assertEquals(Rejection.NotHere(TERMINAL_PLACE), drivers.refused(Action.JoinTerminal("plaza")))
        assertEquals(
            Rejection.NotHere(TERMINAL_PLACE),
            drivers.with {
                it.copy(mining = it.mining.copy(atQuarry = true))
            }.refused(Action.JoinTerminal(TERMINAL_PLACE)),
        )
        assertEquals(
            Rejection.NeedsFranchise,
            drivers.with { it.copy(franchise = null) }.refused(Action.JoinTerminal(TERMINAL_PLACE)),
        )
        assertEquals(
            Rejection.NotOnTricycle,
            drivers.with { it.copy(riding = null) }.refused(Action.JoinTerminal(TERMINAL_PLACE)),
        )
        // Leaving.
        val left = joined.act(Action.LeaveTerminal, "p2")
        assertEquals(listOf("p1"), left.terminal.line)
        assertEquals(Rejection.NotInLine, left.refused(Action.LeaveTerminal, "p2"))
    }

    @Test
    fun movingAwayGettingOffOrBedClearsThePlaceWaitingKeepsIt() {
        val joined = drivers.act(Action.JoinTerminal(TERMINAL_PLACE)).act(Action.JoinTerminal(TERMINAL_PLACE), "p2")
        assertEquals(listOf("p1", "p2"), joined.act(Action.Wait(10)).terminal.line)
        assertEquals(listOf("p2"), joined.act(Action.Walk(1)).terminal.line)
        assertEquals(listOf("p2"), joined.act(Action.RideVehicle(null)).terminal.line)
        val slept = joined.act(Action.Sleep)
        assertEquals(drivers.date, slept.date, "p2 is still up")
        assertEquals(listOf("p2"), slept.terminal.line)
        // The night clears the line and the day's passengers.
        val taken = joined.with { it.copy(clock = Clock.at(7, 59)) }
        val ride = taken.ridesFor(SOLO_PLAYER_ID).first()
        val night = taken.act(Action.TakeRide(ride.id)).act(Action.Sleep).act(Action.Sleep, "p2")
        assertNotEquals(drivers.date, night.date)
        assertEquals(Terminal(), night.terminal)
    }

    @Test
    fun arrivalsAreStablePerSeedDayAndHourWithTheirMultipliers() {
        val s = drivers
        assertEquals(s.passengersAt(7), s.passengersAt(7))
        // Nothing anyone does moves them.
        assertEquals(s.passengersAt(7), s.act(Action.Wait(30)).act(Action.JoinTerminal(TERMINAL_PLACE)).passengersAt(7))
        assertNotEquals(s.passengersAt(7), s.passengersAt(8))
        assertNotEquals(s.passengersAt(7), s.copy(date = GameDate(2)).passengersAt(7))
        assertNotEquals(s.passengersAt(7), s.copy(worldSeed = s.worldSeed + 1).passengersAt(7))
        // 2 an hour, ×2 in a buyer wave's first hour, +1 rain, +1 payday, none outside 06:00–20:00.
        assertEquals(setOf(6, 10, 15), s.tunables.rushHours())
        assertEquals(2, s.passengersAt(7).size)
        assertEquals(4, s.passengersAt(6).size)
        assertEquals(4, s.passengersAt(10).size)
        assertEquals(3, s.copy(weather = Weather.RAIN).passengersAt(7).size)
        val payday = s.copy(date = GameDate(15))
        assertTrue(payday.date.isPayday)
        assertEquals(3, payday.passengersAt(7).size)
        assertEquals(6, payday.copy(weather = Weather.RAIN).passengersAt(10).size)
        assertEquals(0, s.passengersAt(5).size)
        assertEquals(0, s.passengersAt(20).size)
        assertEquals(2, s.passengersAt(19).size)
        // Each passenger: a present villager (never Raf), a village place, a minute in its hour, the inflated fare.
        val present = Villagers.ALL.filter { it.present }.map { it.id }.toSet()
        s.passengersToday().forEach {
            assertTrue(it.villager in present && it.villager != RAF, it.villager)
            assertTrue(it.to in RIDE_PLACES, it.to)
            assertEquals(15L, it.fare)
        }
        assertEquals(17L, s.copy(priceIndexPermille = 1_100).passengersAt(7).first().fare)
        assertEquals(34, s.passengersToday().size)
        assertEquals(s.passengersToday().map { it.id }.toSet().size, s.passengersToday().size)
    }

    @Test
    fun takeTheFirstInLinePassesToTheNextThenRaf() {
        val joined = drivers.act(Action.JoinTerminal(TERMINAL_PLACE)).act(Action.JoinTerminal(TERMINAL_PLACE), "p2")
            .with { it.copy(clock = Clock.at(7, 59)) }.with("p2") { it.copy(clock = Clock.at(7, 59)) }
        val ride = joined.passengersAt(7).first()
        assertEquals(SOLO_PLAYER_ID, joined.offeredTo(ride))
        assertEquals(ride, joined.ridesFor(SOLO_PLAYER_ID).first())
        assertTrue(joined.ridesFor("p2").none { it.id == ride.id })
        assertEquals(Rejection.NotFirst, joined.refused(Action.TakeRide(ride.id), "p2"))
        assertEquals(Rejection.NotFirst, joined.refused(Action.PassRide(ride.id), "p2"))
        // Passed: it goes to p2, who may take it.
        val passed = joined.act(Action.PassRide(ride.id))
        assertEquals(joined.p().clock, passed.p().clock)
        assertEquals(joined.p().cash, passed.p().cash)
        assertEquals("p2", passed.offeredTo(ride))
        assertEquals(Rejection.NotFirst, passed.refused(Action.TakeRide(ride.id)))
        assertEquals(listOf("p1", "p2"), passed.terminal.line)
        val takenByP2 = passed.act(Action.TakeRide(ride.id), "p2")
        assertEquals("p2", takenByP2.terminal.done[ride.id])
        assertEquals(Rejection.RideGone, takenByP2.refused(Action.TakeRide(ride.id)))
        // Both pass: Raf takes it.
        val raf = passed.act(Action.PassRide(ride.id), "p2")
        assertEquals(RAF, raf.terminal.done[ride.id])
        assertEquals(Rejection.RideGone, raf.refused(Action.TakeRide(ride.id)))
        assertEquals(Rejection.RideGone, raf.refused(Action.TakeRide(ride.id), "p2"))
        // Not in line, unknown, not yet arrived or waited too long.
        assertEquals(Rejection.NotInLine, drivers.refused(Action.TakeRide(ride.id)))
        assertEquals(Rejection.RideGone, joined.refused(Action.TakeRide("ride-1-7-99")))
        assertEquals(Rejection.RideGone, joined.refused(Action.TakeRide("nonsense")))
        val early = joined.with { it.copy(clock = Clock(ride.arrives.minutes - 1)) }
        assertEquals(Rejection.RideGone, early.refused(Action.TakeRide(ride.id)))
        val late = joined.with { it.copy(clock = ride.arrives + 60) }
        assertEquals(Rejection.RideGone, late.refused(Action.TakeRide(ride.id)))
        assertNull(joined.with { it.copy(clock = ride.arrives + 59) }.refused(Action.TakeRide(ride.id)))
    }

    @Test
    fun aRidePaysTheFareAndXpMovesTheClockAndRejoinsTheEnd() {
        val joined = drivers.act(Action.JoinTerminal(TERMINAL_PLACE)).act(Action.JoinTerminal(TERMINAL_PLACE), "p2")
            .with { it.copy(clock = Clock.at(7, 59)) }
        val ride = joined.passengersAt(7).first()
        val before = joined.p()
        val after = joined.act(Action.TakeRide(ride.id))
        val p = after.p()
        assertEquals(before.cash + 15, p.cash)
        assertEquals(15L, p.flowsToday[MoneyFlow.FARES_EARNED])
        assertEquals(FlowClass.FAUCET, MoneyFlow.FARES_EARNED.flowClass)
        assertEquals(Clock.at(8, 2), p.clock)
        assertEquals(before.stamina, p.stamina)
        assertEquals(6_000L, p.labor() - before.labor())
        assertEquals(6L, after.tunables.xpFor(XpAction.DRIVE))
        assertEquals(listOf("p2", "p1"), after.terminal.line)
        assertEquals(SOLO_PLAYER_ID, after.terminal.done[ride.id])
        // A driver whose core skill is Labor gets +25%.
        val worker = joined.with { it.copy(role = Role.WORKER) }.act(Action.TakeRide(ride.id)).p()
        assertEquals(7_500L, worker.labor() - joined.with { it.copy(role = Role.WORKER) }.p().labor())
    }

    @Test
    fun theMigrationAndARoundTrip() {
        val state = drivers.act(Action.JoinTerminal(TERMINAL_PLACE)).with { it.copy(clock = Clock.at(7, 59)) }
            .let { s -> s.act(Action.PassRide(s.ridesFor(SOLO_PLAYER_ID).first().id)) }
        val again = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state
        assertEquals(state, again)
        assertEquals(80, SaveCodec.CURRENT_VERSION)
        // A version 74 save: no franchise, no terminal, no transport numbers; they load at their defaults.
        val plain = GameState.newFarmer(seed = 1)
        val text = SaveCodec.encode(plain)
        val v74 = text.replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":74")
            .replace(",\"franchise\":null", "")
            .replace(",\"terminal\":{\"line\":[],\"done\":{},\"passedBy\":{}}", "")
            .replace(Regex(",\"transport\":\\{[^}]*\\}"), "")
        assertTrue("\"franchise\"" !in v74 && "\"terminal\"" !in v74 && "\"transport\"" !in v74)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v74))
        assertEquals(74, loaded.fromVersion)
        assertEquals(plain, loaded.state)
    }

    /**
     * The payback check the ticket asks for (D-1503: owning pays back against leasing in about 15 days of full
     * driving). A full day 06:00–20:00 in line alone on a clear day that isn't a payday takes every passenger.
     */
    @Test
    fun paybackOfOwningAgainstLeasing() {
        val s = drivers
        val rides = s.passengersToday().size
        val fares = rides * s.villageFare()
        val fuel = s.fuelPrice(VehicleKind.TRICYCLE)
        val lease = s.leasePrice(VehicleKind.TRICYCLE)
        val ownDay = fares - fuel
        val leaseDay = fares - fuel - lease
        val price = s.vehiclePrice(VehicleKind.TRICYCLE)
        println(
            "CTL-1008 payback: $rides rides, fares ₱$fares, fuel ₱$fuel, lease ₱$lease a day; own ₱$ownDay, " +
                "lease ₱$leaseDay a day; 15 days own ₱${15 * ownDay} lease ₱${15 * leaseDay}; " +
                "owning pays back against leasing in ${price / lease} days, from nothing in ${price / ownDay}",
        )
        assertEquals(34, rides)
        assertEquals(510L, fares)
        assertEquals(60L, price / lease)
    }
}
