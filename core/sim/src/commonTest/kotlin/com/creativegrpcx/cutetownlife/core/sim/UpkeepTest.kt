package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Weekday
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

/**
 * CTL-1030: building upkeep and closures. Each Sunday night the built buildings that do something pay 5 ‰ of their
 * inflated cost a week out of the Village Fund, in the projects' order; one the Fund can't cover closes and owes its
 * weeks, reopening the night the Fund pays them back; a closed building's work pauses; save 90.
 */
class UpkeepTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.at(clock: Clock, id: String = "p1") = withPlayer(id) { it.copy(clock = clock) }

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** Every player still up goes to bed; the night runs when the last one does. */
    private fun GameState.night(): GameState =
        players.filter { it.bedtime == null }.map { it.id }.fold(this) { s, id -> s.act(Action.Sleep, id) }

    /** Back up at 09:00 the morning after, so the next night can run. */
    private fun GameState.nextNight(): GameState = at(Clock.at(9, 0)).night()

    private fun GameState.notices(kind: NoticeKind): List<List<String>> =
        p().inbox.filter { it.kind == kind && it.day == date.day }.map { it.args }

    private fun GameState.upkeepEntries(): List<FundEntry> = fundBook.entries.filter { it.line == FundLine.UPKEEP }

    /**
     * A farmer with no stall (so no rent reaches the Fund) on [day] (42: Rainy 14, a Sunday) at 09:00, the world at
     * [level] with [built] built and [fund] in the Village Fund, the AI Chief off, no weather or events.
     */
    private fun world(
        built: Set<TownProject> = UpkeepTunables.DEFAULT_UPKEEP_BUILDINGS.toSet(),
        fund: Long = 10_000,
        day: Int = 42,
        level: TownLevel = TownLevel.CITY,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val state = farmer.copy(
            date = GameDate(day),
            forecast = emptyList(),
            population = 1_000,
            townLevel = level,
            projects = built,
            villageFund = fund,
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
            ),
        ).withPlayer {
            it.copy(plots = it.plots.take(2), stall = null, clock = Clock.at(9, 0), inventory = Inventory())
        }
        return state.copy(fundBook = FundBook.opened(fund, state.date))
    }

    private fun GameState.upkeepOn(on: Boolean): GameState {
        val g = tunables.government
        return copy(
            tunables = tunables.copy(
                government = g.copy(town = g.town.copy(upkeep = g.town.upkeep.copy(enabled = on))),
            ),
        )
    }

    private fun GameState.pains(change: (GrowingPainsTunables) -> GrowingPainsTunables): GameState {
        val g = tunables.government
        return copy(
            tunables = tunables.copy(government = g.copy(town = g.town.copy(pains = change(g.town.pains)))),
        )
    }

    @Test
    fun theUpkeepNumbers() {
        val upkeep = Balance.DEFAULT.government.town.upkeep
        assertTrue(upkeep.enabled)
        assertEquals(5, upkeep.permillePerWeek)
        assertEquals(
            listOf(
                TownProject.PUBLIC_SCHOOL,
                TownProject.HEALTH_CENTER,
                TownProject.NEW_TERMINAL,
                TownProject.WASTE_FACILITY,
                TownProject.AFFORDABLE_HOUSING,
            ),
            upkeep.buildings,
        )
        assertEquals(FlowClass.SINK, MoneyFlow.UPKEEP.flowClass)
        assertFalse(FundLine.UPKEEP.inflow)
        assertTrue(FundLine.UPKEEP.entries)
        assertEquals(Weekday.SUNDAY, GameDate(42).weekday)
    }

    @Test
    fun eachWeeksAmountsInTheProjectsOrder() {
        // Only the buildings that do something: the road repair and the court cost nothing.
        val s = world(built = UpkeepTunables.DEFAULT_UPKEEP_BUILDINGS.toSet() + TownProject.QUARRY_ROAD)
        assertEquals(
            listOf(
                UpkeepLine(TownProject.HEALTH_CENTER, 500),
                UpkeepLine(TownProject.PUBLIC_SCHOOL, 500),
                UpkeepLine(TownProject.NEW_TERMINAL, 750),
                UpkeepLine(TownProject.WASTE_FACILITY, 600),
                UpkeepLine(TownProject.AFFORDABLE_HOUSING, 1_000),
            ),
            s.upkeepWeek(),
        )
        assertEquals(3_350, s.upkeepDue())
        // Inflated like other prices: 10% inflation, 5 ‰ of ₱110,000.
        val inflated = s.copy(priceIndexPermille = 1_100)
        assertEquals(550, inflated.upkeepOf(TownProject.PUBLIC_SCHOOL))
        assertEquals(inflated.inflated(500), inflated.upkeepOf(TownProject.PUBLIC_SCHOOL))
        // Nothing built, nothing due; upkeep off, nothing listed.
        assertTrue(world(built = emptySet()).upkeepWeek().isEmpty())
        assertTrue(s.upkeepOn(false).upkeepWeek().isEmpty())
        assertEquals(0, s.upkeepOn(false).upkeepDue())
    }

    @Test
    fun sundayNightPaysEachWeekOutOfTheFund() {
        // Saturday night pays nothing.
        val saturday = world(day = 41).night()
        assertEquals(10_000, saturday.villageFund)
        assertTrue(saturday.upkeepEntries().isEmpty())
        // Sunday night pays every building, the reserve no shield, each an entry by the village for its project.
        val sunday = world().night()
        assertEquals(10_000 - 3_350, sunday.villageFund)
        assertEquals(
            listOf(
                TownProject.HEALTH_CENTER to 500L,
                TownProject.PUBLIC_SCHOOL to 500L,
                TownProject.NEW_TERMINAL to 750L,
                TownProject.WASTE_FACILITY to 600L,
                TownProject.AFFORDABLE_HOUSING to 1_000L,
            ),
            sunday.upkeepEntries().map { it.project to it.pesos },
        )
        assertTrue(sunday.upkeepEntries().all { it.who == FundBook.VILLAGE && it.day == 42 })
        assertEquals(3_350, sunday.fundBook.thisSeason.total(FundLine.UPKEEP))
        assertEquals(sunday.villageFund, sunday.fundBook.thisSeason.closing)
        assertTrue(sunday.closedBuildings.isEmpty())
        assertNull(sunday.lastNight?.closures)
        // No player's flows carry it.
        assertNull(sunday.p().flowsToday[MoneyFlow.UPKEEP])
        // The reserve doesn't shield it: ₱3,350 in the Fund pays every week down to 0.
        assertEquals(0, world(fund = 3_350).night().villageFund)
    }

    @Test
    fun aShortFundClosesTheFirstItCantCoverAndPaysTheNext() {
        val built = setOf(TownProject.HEALTH_CENTER, TownProject.NEW_TERMINAL, TownProject.WASTE_FACILITY)
        // ₱1,100: the health center's 500, the terminal's 750 doesn't fit and closes, the waste facility's 600 does.
        val night = world(built = built, fund = 1_100).night()
        assertEquals(0, night.villageFund)
        assertEquals(mapOf(TownProject.NEW_TERMINAL to ClosedBuilding(since = 42, owed = 750)), night.closedBuildings)
        assertEquals(
            listOf(TownProject.HEALTH_CENTER, TownProject.WASTE_FACILITY),
            night.upkeepEntries().map { it.project },
        )
        assertEquals(BuildingClosures(closed = listOf(TownProject.NEW_TERMINAL)), night.lastNight?.closures)
        assertEquals(listOf(listOf("NEW_TERMINAL", "750")), night.notices(NoticeKind.BUILDING_CLOSED))
        assertTrue(night.p().inbox.last { it.kind == NoticeKind.BUILDING_CLOSED }.from == NoticeFrom.VILLAGE_HALL)
        assertFalse(night.buildingOpen(TownProject.NEW_TERMINAL))
        assertTrue(night.buildingClosed(TownProject.NEW_TERMINAL))
        assertTrue(night.buildingOpen(TownProject.WASTE_FACILITY))
        // What the Fund owes now: next Sunday's weeks for the open ones and the terminal's arrears.
        assertEquals(500 + 750 + 600L, night.upkeepDue())
    }

    @Test
    fun arrearsGrowEachSundayWhileClosed() {
        val built = setOf(TownProject.NEW_TERMINAL)
        var s = world(built = built, fund = 0).night()
        assertEquals(ClosedBuilding(42, 750), s.closedBuildings[TownProject.NEW_TERMINAL])
        repeat(6) { s = s.nextNight() }
        assertEquals(ClosedBuilding(42, 750), s.closedBuildings[TownProject.NEW_TERMINAL])
        // The next Sunday adds its week instead of paying; no notice again.
        s = s.nextNight()
        assertEquals(49, s.date.day - 1)
        assertEquals(ClosedBuilding(42, 1_500), s.closedBuildings[TownProject.NEW_TERMINAL])
        assertTrue(s.notices(NoticeKind.BUILDING_CLOSED).isEmpty())
        assertNull(s.lastNight?.closures)
        assertTrue(s.upkeepEntries().isEmpty())
    }

    @Test
    fun aClosedBuildingReopensTheNightTheFundCoversIt() {
        val built = setOf(TownProject.NEW_TERMINAL, TownProject.WASTE_FACILITY)
        val closed = world(built = built, fund = 0).night()
        assertEquals(setOf(TownProject.NEW_TERMINAL, TownProject.WASTE_FACILITY), closed.closedBuildings.keys)
        // Monday: ₱800 pays the terminal's 750 first (the projects' order); the waste facility's 600 doesn't fit in
        // the 50 left.
        val monday = closed.copy(villageFund = 800).nextNight()
        assertEquals(50, monday.villageFund)
        assertEquals(setOf(TownProject.WASTE_FACILITY), monday.closedBuildings.keys)
        assertEquals(BuildingClosures(reopened = listOf(TownProject.NEW_TERMINAL)), monday.lastNight?.closures)
        assertEquals(listOf(listOf("NEW_TERMINAL")), monday.notices(NoticeKind.BUILDING_REOPENED))
        assertEquals(
            FundEntry(43, FundLine.UPKEEP, 750, FundBook.VILLAGE, TownProject.NEW_TERMINAL, approvedBy = "carmen"),
            monday.upkeepEntries().last(),
        )
        assertTrue(monday.buildingOpen(TownProject.NEW_TERMINAL))
        // Exactly what it owes reopens it too: the reserve doesn't shield arrears.
        val tuesday = monday.copy(villageFund = 600).nextNight()
        assertEquals(0, tuesday.villageFund)
        assertTrue(tuesday.closedBuildings.isEmpty())
    }

    @Test
    fun arrearsComeBeforeTheAiChiefsFunding() {
        val g = Balance.DEFAULT.government
        val closed = world(built = setOf(TownProject.NEW_TERMINAL), fund = 0).night()
        val chief = closed.copy(
            villageFund = 5_000,
            townProject = ProjectRun(TownProject.WAITING_SHED, startedOn = 40),
            tunables = closed.tunables.copy(government = closed.tunables.government.copy(aiChiefBuilds = true)),
        )
        val night = chief.nextNight()
        assertTrue(night.closedBuildings.isEmpty())
        // 5,000 − 750 arrears = 4,250; the project takes what lies above the ₱3,000 reserve.
        assertEquals(4_250 - g.fundReservePesos, night.townProject?.funded)
        assertEquals(g.fundReservePesos, night.villageFund)
    }

    @Test
    fun theClosedSchoolHoldsNoLessonsAndChargesNoFee() {
        val pupil = Child("child-1", "Luz", Pronoun.SHE, GameDate(1), adopted = true, ageAtArrival = 1)
        // Day 40, Rainy 12, a Friday: a school day.
        val open = world(built = setOf(TownProject.PUBLIC_SCHOOL), day = 40)
            .withPlayer { it.copy(family = Family(listOf(pupil))) }
        assertTrue(isSchoolDay(open.date))
        assertEquals(open.inflated(open.tunables.family.schoolFeePesos), open.schoolFee(open.p()))
        assertTrue(open.withSchoolDay(open.p()).family.children.single().skills.values.sum() > 0)
        val shut = open.copy(closedBuildings = mapOf(TownProject.PUBLIC_SCHOOL to ClosedBuilding(35, 500)))
        assertEquals(0, shut.schoolFee(shut.p()))
        assertEquals(shut.p(), shut.withSchoolDay(shut.p()))
        // Not built at all: school runs as before (CTL-918).
        val unbuilt = open.copy(projects = emptySet())
        assertEquals(open.schoolFee(open.p()), unbuilt.schoolFee(unbuilt.p()))
        // Upkeep off: a closed entry closes nothing.
        assertEquals(open.schoolFee(open.p()), shut.upkeepOn(false).schoolFee(shut.p()))
    }

    @Test
    fun theClosedHealthCenterPausesTheDeskFromTown() {
        val closedCenter = mapOf(TownProject.HEALTH_CENTER to ClosedBuilding(35, 500))
        fun worker(level: TownLevel, closed: Boolean) = world(built = setOf(TownProject.HEALTH_CENTER), level = level)
            .copy(closedBuildings = if (closed) closedCenter else emptyMap())
            .withPlayer { it.copy(post = Post.HEALTH_WORKER) }
            .at(Clock.at(8, 0))
        assertEquals(
            Rejection.BuildingClosed(TownProject.HEALTH_CENTER),
            worker(TownLevel.TOWN, closed = true).refused(Action.WorkShift(Job.HEALTH_DESK)),
        )
        assertEquals(
            Rejection.BuildingClosed(TownProject.HEALTH_CENTER),
            worker(TownLevel.CITY, closed = true).refused(Action.WorkShift(Job.HEALTH_DESK)),
        )
        assertNull(worker(TownLevel.TOWN, closed = false).refused(Action.WorkShift(Job.HEALTH_DESK)))
        // In a Village the desk has no building: it works.
        assertNull(worker(TownLevel.VILLAGE, closed = true).refused(Action.WorkShift(Job.HEALTH_DESK)))
        // The Watch has nothing to do with it.
        val watch = worker(TownLevel.TOWN, closed = true).withPlayer { it.copy(post = Post.WATCH) }.at(Clock.at(18, 0))
        assertNull(watch.refused(Action.WorkShift(Job.WATCH_PATROL)))
    }

    @Test
    fun theCityBuildingsClosedLeaveTheirPainsUnfixed() {
        val built = setOf(TownProject.NEW_TERMINAL, TownProject.WASTE_FACILITY, TownProject.AFFORDABLE_HOUSING)
        // Thresholds at 0 so traffic and pollution would run without their building.
        val open = world(built = built).pains { it.copy(trafficThreshold = 0, pollutionKg = 0) }
        assertFalse(open.risingCosts())
        assertFalse(open.traffic())
        assertFalse(open.polluted())
        val shut = open.copy(closedBuildings = built.associateWith { ClosedBuilding(35, 500) })
        assertTrue(shut.risingCosts())
        assertTrue(shut.traffic())
        assertTrue(shut.polluted())
        assertEquals(setOf(GrowingPain.COSTS, GrowingPain.TRAFFIC, GrowingPain.POLLUTION), shut.painsNow())
        // Upkeep off: built is open.
        assertTrue(shut.upkeepOn(false).painsNow().isEmpty())
    }

    @Test
    fun neverALevelDown() {
        val night = world(fund = 0).night()
        assertEquals(UpkeepTunables.DEFAULT_UPKEEP_BUILDINGS.toSet(), night.closedBuildings.keys)
        assertEquals(TownLevel.CITY, night.townLevel)
        // Closed buildings still count as built for the town levels.
        assertEquals(UpkeepTunables.DEFAULT_UPKEEP_BUILDINGS.toSet(), night.projects)
        assertEquals(5, night.notices(NoticeKind.BUILDING_CLOSED).size)
    }

    @Test
    fun upkeepOffPaysNothingAndClosesNothing() {
        val night = world(fund = 0).upkeepOn(false).night()
        assertTrue(night.closedBuildings.isEmpty())
        assertTrue(night.upkeepEntries().isEmpty())
        assertTrue(night.buildingOpen(TownProject.HEALTH_CENTER))
        assertEquals(10_000, world().upkeepOn(false).night().villageFund)
    }

    @Test
    fun theFundBookMatchesTheFundAcrossAWeek() {
        var s = world(fund = 2_000)
        repeat(8) {
            s = s.nextNight()
            assertEquals(s.villageFund, s.fundBook.thisSeason.closing)
        }
    }

    @Test
    fun saveVersion90RoundTripsAndMigrates() {
        val s = world().copy(closedBuildings = mapOf(TownProject.HEALTH_CENTER to ClosedBuilding(42, 1_000)))
        assertEquals(DecodeResult.Ok(s, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(s)))
        assertEquals(90, SaveCodec.CURRENT_VERSION)
        // A version 89 save: no upkeep tunables, nothing closed.
        val root = Json.parseToJsonElement(SaveCodec.encode(world())).jsonObject
        val saved = root.getValue("state").jsonObject
        val tunables = saved.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = JsonObject(government.getValue("town").jsonObject - "upkeep")
        val old = JsonObject(
            (saved - "closedBuildings") +
                ("tunables" to JsonObject(tunables + ("government" to JsonObject(government + ("town" to town))))),
        )
        val v89 = JsonObject(root + ("version" to JsonPrimitive(89)) + ("state" to old)).toString()
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v89))
        assertEquals(89, loaded.fromVersion)
        assertEquals(UpkeepTunables(), loaded.state.tunables.government.town.upkeep)
        assertTrue(loaded.state.closedBuildings.isEmpty())
        assertEquals(world(), loaded.state)
    }

    @Test
    fun theNewRefusalSerializes() {
        val json = Json { classDiscriminator = "type" }
        val refusal: Rejection = Rejection.BuildingClosed(TownProject.HEALTH_CENTER)
        val text = json.encodeToString(Rejection.serializer(), refusal)
        assertEquals(refusal, json.decodeFromString(Rejection.serializer(), text))
    }
}
