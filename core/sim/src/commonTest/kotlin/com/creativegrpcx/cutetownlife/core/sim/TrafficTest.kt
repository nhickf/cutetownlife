package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-1025: traffic at City level (motor trips × 125% while franchises and motor vehicles reach 4, until the new
 * terminal or the council's franchise cap), the cap's vote and refusal, the AI Chief's proposal and save 87.
 */
class TrafficTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.acted(action: Action, id: String = "p1"): Outcome {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome
    }

    private fun GameState.act(action: Action, id: String = "p1"): GameState = acted(action, id).state

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** Every player still up goes to bed; the night runs when the last one does. */
    private fun GameState.night(): GameState =
        players.filter { it.bedtime == null }.map { it.id }.fold(this) { s, id -> s.act(Action.Sleep, id) }

    /** Back up at 09:00 the morning after, so the next night can run. */
    private fun GameState.nextNight(): GameState =
        copy(players = players.map { it.copy(clock = Clock.at(9, 0)) }).night()

    private fun GameState.painNotices(id: String = "p1"): List<List<String>> =
        p(id).inbox.filter { it.kind == NoticeKind.GROWING_PAIN && it.day == date.day }.map { it.args }

    /**
     * A City farmer on day 40 at 09:00 with a driver's license, the quarry pass and the road built, no weather or
     * events, the AI Chief off; the only vehicles are a bicycle and a kariton (traffic's count 0).
     */
    private fun world(level: TownLevel = TownLevel.CITY): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(40),
            forecast = emptyList(),
            weather = Weather.CLEAR,
            population = 1_000,
            townLevel = level,
            economyEvents = emptyList(),
            projects = farmer.projects + TownProject.QUARRY_ROAD,
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
            ),
        ).withPlayer {
            it.copy(
                clock = Clock.at(9, 0),
                cash = 20_000,
                stamina = 500,
                license = License(sinceDay = 1, professional = true),
                mining = it.mining.copy(pass = true),
                vehicles = mapOf(
                    VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE),
                    VehicleKind.KARITON to Vehicle(VehicleKind.KARITON),
                ),
            )
        }
    }

    /** [this] with p1 holding a tricycle (and its franchise), a motorcycle and a jeepney: traffic's count 4. */
    private fun GameState.busy(): GameState = withPlayer {
        it.copy(
            franchise = Franchise(sinceDay = 1),
            vehicles = it.vehicles + mapOf(
                VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE),
                VehicleKind.MOTORCYCLE to Vehicle(VehicleKind.MOTORCYCLE),
                VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY),
            ),
        )
    }

    private fun GameState.switched(on: Boolean): GameState {
        val g = tunables.government
        return copy(
            tunables = tunables.copy(
                government = g.copy(town = g.town.copy(pains = g.town.pains.copy(enabled = on))),
            ),
        )
    }

    private fun GameState.plusPlayer(id: String, change: (Player) -> Player = { it }) =
        copy(players = players + change(Player(id = id, name = id.uppercase(), cash = 500, clock = Clock.at(9, 0))))

    @Test
    fun theNumbers() {
        val pains = Balance.DEFAULT.government.town.pains
        assertEquals(4, pains.trafficThreshold)
        assertEquals(125, pains.trafficPercent)
        assertEquals(3, pains.franchiseCap)
        assertEquals(7, pains.trafficCapNights)
    }

    @Test
    fun theCountTakesFranchisesAndPlayersMotorVehicles() {
        val s = world()
        assertEquals(0, s.trafficCount(), "a bicycle and a kariton go around")
        val counted = s.withPlayer {
            it.copy(
                franchise = Franchise(sinceDay = 1),
                routeFranchise = Franchise(sinceDay = 1),
                vehicles = it.vehicles + (VehicleKind.MOTORCYCLE to Vehicle(VehicleKind.MOTORCYCLE)),
                fleet = listOf(Vehicle(VehicleKind.TRICYCLE)),
            )
        }
        assertEquals(4, counted.trafficCount(), "two franchises, the motorcycle and a spare tricycle")
        // Raf's leased tricycle isn't a player's; another player's leased one counts with the lessee.
        val rafs = s.withPlayer {
            it.copy(vehicles = it.vehicles + (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, leased = true)))
        }
        assertEquals(0, rafs.trafficCount())
        val fromMara = s.withPlayer {
            it.copy(
                vehicles = it.vehicles +
                    (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, leased = true, owner = "p2")),
            )
        }
        assertEquals(1, fromMara.trafficCount())
        // One on order doesn't count yet.
        val ordered = s.withPlayer { it.copy(vehicleOrder = VehicleOrder(VehicleKind.JEEPNEY, day = 40)) }
        assertEquals(0, ordered.trafficCount())
    }

    @Test
    fun trafficOnlyInACityWithPainsOnBelowTheTerminal() {
        val busy = world().busy()
        assertTrue(busy.traffic())
        assertEquals(setOf(GrowingPain.TRAFFIC), busy.painsNow() - GrowingPain.COSTS)
        listOf(TownLevel.VILLAGE, TownLevel.TOWN).forEach { level ->
            val below = world(level).busy()
            assertFalse(below.traffic(), "$level")
            assertEquals(120, below.jeepneyTripMinutes())
            assertEquals(3, below.rideMinutes())
        }
        assertFalse(busy.switched(on = false).traffic())
        assertFalse(busy.copy(projects = busy.projects + TownProject.NEW_TERMINAL).traffic())
        assertFalse(busy.copy(franchiseCap = true).traffic())
        assertTrue(busy.copy(franchiseCap = true).trafficWithoutCap())
        // Three isn't enough.
        val three = busy.withPlayer { it.copy(vehicles = it.vehicles - VehicleKind.JEEPNEY) }
        assertEquals(3, three.trafficCount())
        assertFalse(three.traffic())
    }

    @Test
    fun motorTripsTakeAQuarterLongerRoundedUp() {
        val busy = world().busy()
        assertEquals(4, busy.rideMinutes(), "3 min × 125% = 3.75, rounded up")
        assertEquals(150, busy.jeepneyTripMinutes())
        assertEquals(19, busy.trafficMinutes(15))
        assertEquals(15, world().trafficMinutes(15))
    }

    @Test
    fun theJeepneyTripRunsLongerInTraffic() {
        val driver = world().busy().withPlayer {
            it.copy(clock = Clock.at(6, 0), routeFranchise = Franchise(sinceDay = 1), riding = VehicleKind.JEEPNEY)
        }
        assertTrue(driver.traffic())
        val drove = driver.act(Action.DriveJeepneyTrip(TERMINAL_PLACE))
        assertEquals(Clock.at(6, 0) + 150, drove.p().clock)
        val calm = driver.copy(projects = driver.projects + TownProject.NEW_TERMINAL)
        assertEquals(Clock.at(6, 0) + 120, calm.act(Action.DriveJeepneyTrip(TERMINAL_PLACE)).p().clock)
    }

    @Test
    fun aMotorQuarryTripIsSlowedAndABicycleOrWalkingIsNot() {
        val busy = world().busy()
        fun trip(state: GameState, action: Action) = state.act(action).p().clock.minutes - state.p().clock.minutes
        assertEquals(19, trip(busy, Action.GoToQuarry(by = VehicleKind.MOTORCYCLE)), "15 min × 125%")
        assertEquals(23, trip(busy, Action.GoToQuarry(by = VehicleKind.TRICYCLE)), "18 min × 125% = 22.5")
        assertEquals(25, trip(busy, Action.GoToQuarry(by = VehicleKind.BICYCLE)))
        assertEquals(60, trip(busy, Action.GoToQuarry(by = VehicleKind.KARITON)))
        assertEquals(60, trip(busy, Action.GoToQuarry(walk = true)))
        assertEquals(15, trip(world().busy().switched(on = false), Action.GoToQuarry(by = VehicleKind.MOTORCYCLE)))
        // A worn motorcycle goes at walking pace, which traffic leaves alone.
        val worn = busy.withPlayer {
            it.copy(
                vehicles = it.vehicles + (VehicleKind.MOTORCYCLE to Vehicle(VehicleKind.MOTORCYCLE, condition = 40)),
            )
        }
        assertEquals(60, trip(worn, Action.GoToQuarry(by = VehicleKind.MOTORCYCLE)))
        // And back.
        val there = busy.act(Action.GoToQuarry(by = VehicleKind.MOTORCYCLE))
        assertEquals(19, trip(there, Action.LeaveQuarry(by = VehicleKind.MOTORCYCLE)))
    }

    private fun GameState.withLoadedHaul(riding: VehicleKind, kg: Long = 30): GameState = copy(
        requests = listOf(
            Request(
                id = 1,
                kind = RequestKind.HAUL,
                requester = "rosa",
                itemId = "rice",
                count = kg,
                pay = 180,
                postedOn = 40,
                dueDay = 41,
                takenBy = "p1",
                place = "Market",
                to = "Eatery",
                pickedUp = true,
            ),
        ),
        nextRequestId = 2,
    ).withPlayer { it.copy(riding = riding) }

    @Test
    fun aHaulOnAMotorVehicleIsSlowedOnABicycleNot() {
        val busy = world().busy()
        fun delivery(state: GameState) =
            state.act(Action.FinishRequest(1, spot = "Eatery")).p().clock.minutes - state.p().clock.minutes
        val tricycle = busy.withLoadedHaul(VehicleKind.TRICYCLE)
        assertEquals(5, delivery(tricycle), "half of 8 across = 4, × 125% = 5")
        assertEquals(5, tricycle.haulTripMinutes(tricycle.p()))
        val calm = busy.copy(projects = busy.projects + TownProject.NEW_TERMINAL).withLoadedHaul(VehicleKind.TRICYCLE)
        assertEquals(4, delivery(calm))
        assertEquals(6, delivery(busy.withLoadedHaul(VehicleKind.BICYCLE)), "half of 12")
        assertEquals(10, delivery(busy.withLoadedHaul(VehicleKind.KARITON)), "half of 20")
        // Too late counts the slowed minutes: 23:56 + 5 runs past the day's end, + 4 wouldn't.
        val late = tricycle.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 4)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 1), late.refused(Action.FinishRequest(1, spot = "Eatery")))
    }

    @Test
    fun trafficStartsAndEndsOnceWithItsNotice() {
        val busy = world().busy()
        val first = busy.night()
        assertEquals(listOf(listOf("traffic", "started")), first.painNotices().filter { it[0] == "traffic" })
        assertEquals(40, first.trafficSince)
        assertTrue(assertNotNull(first.lastNight?.pains).traffic)
        val second = first.nextNight()
        assertTrue(second.painNotices().none { it[0] == "traffic" })
        assertEquals(40, second.trafficSince, "it keeps the night it started")
        // The new terminal built ends it.
        val terminal = second.copy(projects = second.projects + TownProject.NEW_TERMINAL).nextNight()
        assertEquals(listOf(listOf("traffic", "ended")), terminal.painNotices().filter { it[0] == "traffic" })
        assertNull(terminal.trafficSince)
        assertFalse(GrowingPain.TRAFFIC in terminal.painsRunning)
    }

    /** [this] with p1 the Chief. */
    private fun GameState.playerChief(): GameState = copy(offices = offices.copy(chief = Holder.Player("p1")))

    @Test
    fun theChiefProposesTheCapAndTheCouncilEndsTheTraffic() {
        val running = world().busy().playerChief().night().withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertTrue(running.traffic())
        assertEquals(Rejection.CapUnchanged(false), running.refused(Action.ProposeChange(Change.CapFranchises(false))))
        val proposed = running.act(Action.ProposeChange(Change.CapFranchises(true)))
        assertEquals(Change.CapFranchises(true), proposed.proposal?.change)
        val voted = proposed.night()
        val result = assertNotNull(voted.lastNight?.councilVote)
        assertTrue(result.passed, "the AI councilors vote yes while traffic runs")
        assertEquals(3, result.yes)
        assertTrue(voted.franchiseCap)
        assertFalse(voted.traffic())
        assertEquals(listOf(listOf("traffic", "ended")), voted.painNotices().filter { it[0] == "traffic" })
        val notice = voted.p().inbox.last { it.kind == NoticeKind.COUNCIL_RESULT }
        assertEquals(listOf("franchiseCap", "on"), notice.args.take(2))
        assertEquals("passed", notice.args[6])
        // Lifting it: the AI councilors say no while traffic would come back.
        val lift = voted.withPlayer { it.copy(clock = Clock.at(9, 0)) }
            .act(Action.ProposeChange(Change.CapFranchises(false))).night()
        assertFalse(assertNotNull(lift.lastNight?.councilVote).passed)
        assertTrue(lift.franchiseCap)
        // Once the new terminal stands they say yes.
        val built = lift.copy(projects = lift.projects + TownProject.NEW_TERMINAL)
            .withPlayer { it.copy(clock = Clock.at(9, 0)) }
            .act(Action.ProposeChange(Change.CapFranchises(false))).night()
        assertTrue(assertNotNull(built.lastNight?.councilVote).passed)
        assertFalse(built.franchiseCap)
    }

    @Test
    fun theCapIsProposedOnlyInACityWithPainsOn() {
        listOf(world(TownLevel.TOWN), world().switched(on = false)).forEach { s ->
            assertEquals(
                Rejection.NoGrowingPains,
                s.busy().playerChief().refused(Action.ProposeChange(Change.CapFranchises(true))),
            )
        }
        assertEquals(Rejection.NotChief, world().busy().refused(Action.ProposeChange(Change.CapFranchises(true))))
    }

    @Test
    fun theCapRefusesFranchisesPastThree() {
        // p2 and p3 hold tricycle franchises, p1 a route franchise and a jeepney: 3 franchises.
        val capped = world().plusPlayer("p2") { it.copy(franchise = Franchise(sinceDay = 1)) }
            .plusPlayer("p3") { it.copy(franchise = Franchise(sinceDay = 1)) }
            .withPlayer {
                it.copy(
                    routeFranchise = Franchise(sinceDay = 1),
                    vehicles = it.vehicles + (VehicleKind.JEEPNEY to Vehicle(VehicleKind.JEEPNEY)),
                )
            }
            .copy(franchiseCap = true)
        assertEquals(Rejection.FranchisesCapped(3), capped.refused(Action.BuyFranchise))
        assertEquals(Rejection.FranchisesCapped(3), capped.franchiseRefusal("p1"))
        // The route franchise likewise.
        val routeless = capped.withPlayer {
            it.copy(routeFranchise = null, franchise = Franchise(sinceDay = 1))
        }
        assertEquals(Rejection.FranchisesCapped(3), routeless.refused(Action.BuyRouteFranchise))
        // Below the cap, without it, or below City: sold.
        val two = capped.copy(players = capped.players.filter { it.id != "p3" })
        assertNull(two.franchiseRefusal("p1"))
        assertNull(capped.copy(franchiseCap = false).franchiseRefusal("p1"))
        assertNull(capped.copy(townLevel = TownLevel.TOWN).franchiseRefusal("p1"))
        assertNull(capped.switched(on = false).franchiseRefusal("p1"))
        // One already held is kept: the refusal is for new ones.
        assertEquals(Rejection.AlreadyFranchised, capped.refused(Action.BuyFranchise, "p2"))
    }

    @Test
    fun theAiChiefAsksForTheCapAfterAWeekOfTraffic() {
        // A council with a player on it (p2 holds Ben's seat); traffic started on day 33's night.
        val base = world().busy().plusPlayer("p2")
            .copy(
                offices = world().offices.let { o ->
                    o.copy(council = listOf(Holder.Player("p2")) + o.council.drop(1))
                },
                painsRunning = setOf(GrowingPain.COSTS, GrowingPain.TRAFFIC),
            )
        val week = base.copy(trafficSince = 33).night()
        val asked = assertNotNull(week.proposal)
        assertEquals(Change.CapFranchises(true), asked.change)
        assertEquals("rosa", asked.by)
        assertEquals(41, asked.day, "voted tomorrow night")
        // Six nights: not yet.
        assertNull(base.copy(trafficSince = 34).night().proposal)
        // No player on the council: the AI Chief doesn't ask.
        assertNull(base.copy(trafficSince = 33, offices = world().offices).night().proposal)
        // The next night the council votes: p2 abstains, the two AI councilors say yes.
        val voted = week.nextNight()
        val result = assertNotNull(voted.lastNight?.councilVote)
        assertTrue(result.passed)
        assertEquals(1, result.abstained)
        assertTrue(voted.franchiseCap)
        assertNull(voted.trafficSince)
    }

    @Test
    fun theCapAndTrafficAreSaved() {
        val s = world().busy().copy(franchiseCap = true, trafficSince = 33)
        assertEquals(s, assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(s))).state)
        assertEquals(88, SaveCodec.CURRENT_VERSION)
        val proposal = world().copy(proposal = Proposal(1, Change.CapFranchises(true), by = "rosa", day = 41))
        assertEquals(proposal, assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(proposal))).state)
    }
}
