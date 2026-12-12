package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-1024: growing pains' switch, the City projects and rising costs (rents and the land tax's property value × 115%
 * at City level until affordable housing is built), the GROWING_PAIN notice and save 86.
 */
class GrowingPainsTest {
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

    private fun GameState.painNotices(id: String = "p1"): List<List<String>> =
        p(id).inbox.filter { it.kind == NoticeKind.GROWING_PAIN && it.day == date.day }.map { it.args }

    /**
     * A calm farmer on [day] (40: Rainy 12, not a season's first night) at 09:00 with a stall and two plots, the world at
     * [level], the AI Chief off, no weather or events.
     */
    private fun world(day: Int = 40, level: TownLevel = TownLevel.CITY): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(day),
            forecast = emptyList(),
            population = 1_000,
            townLevel = level,
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
            ),
        ).withPlayer {
            it.copy(plots = it.plots.take(2), stall = Stall(), clock = Clock.at(9, 0), inventory = Inventory())
        }
    }

    private fun GameState.switched(on: Boolean): GameState {
        val g = tunables.government
        return copy(
            tunables = tunables.copy(
                government = g.copy(town = g.town.copy(pains = g.town.pains.copy(enabled = on))),
            ),
        )
    }

    @Test
    fun theNumbers() {
        val pains = Balance.DEFAULT.government.town.pains
        assertTrue(pains.enabled)
        assertEquals(115, pains.risingCostsPercent)
        assertEquals(4, pains.trafficThreshold)
        assertEquals(125, pains.trafficPercent)
        assertEquals(2_000L, pains.pollutionKg)
        assertEquals(28, pains.pollutionDays)
        assertEquals(10, pains.pollutionBitePercent)
        assertEquals(2, pains.pollutionSickPercent)
        assertEquals(5, pains.cleanUpJoins)
        assertEquals(28, pains.cleanUpDays)
        assertEquals(60, pains.cleanUpMinutes)
        assertEquals(10, pains.cleanUpStamina)
        assertEquals(20, pains.cleanUpXp)
        assertEquals(60, pains.quarryQuotaKg)
        assertEquals(3, pains.franchiseCap)
        val g = Balance.DEFAULT.government
        assertEquals(
            ProjectSpec(150_000, ProjectSize.BIG, 14, townLevel = TownLevel.CITY),
            g.projects[TownProject.NEW_TERMINAL],
        )
        assertEquals(
            ProjectSpec(120_000, ProjectSize.BIG, 14, townLevel = TownLevel.CITY),
            g.projects[TownProject.WASTE_FACILITY],
        )
        assertEquals(
            ProjectSpec(200_000, ProjectSize.BIG, 14, townLevel = TownLevel.CITY),
            g.projects[TownProject.AFFORDABLE_HOUSING],
        )
        // At the end of the AI Chief's order, after the legacy projects; none of them legacy.
        assertEquals(
            listOf(TownProject.NEW_TERMINAL, TownProject.WASTE_FACILITY, TownProject.AFFORDABLE_HOUSING),
            g.projectOrder.takeLast(3),
        )
        assertEquals(TownProject.BEACH_RESORT, g.projectOrder[g.projectOrder.size - 4])
        assertTrue(GovernmentTunables.CITY_PROJECTS.keys.none { g.isLegacy(it) })
    }

    @Test
    fun nothingChangesAtVillageOrTown() {
        listOf(TownLevel.VILLAGE, TownLevel.TOWN).forEach { level ->
            val s = world(level = level)
            assertFalse(s.painsActive(), "$level")
            assertFalse(s.risingCosts(), "$level")
            assertEquals(s.tunables.stallRent, s.stallRentNow())
            assertEquals(s.tunables.plotRentPerSeason, s.plotRentNow())
            assertEquals(roundDiv(s.propertyValue(s.p()) * s.tunables.landTaxPermille, 1_000), s.landTax(s.p()))
            val after = s.night()
            assertNull(after.lastNight?.pains)
            assertTrue(after.painNotices().isEmpty())
            assertTrue(after.painsRunning.isEmpty())
        }
    }

    @Test
    fun aCityPaysRentsAndLandTaxAt115Percent() {
        val s = world()
        assertTrue(s.painsActive())
        assertTrue(s.risingCosts())
        val t = s.tunables
        assertEquals(roundDiv(t.stallRent * 115, 100), s.stallRentNow())
        assertEquals(roundDiv(t.plotRentPerSeason * 115, 100), s.plotRentNow())
        assertEquals(316L, s.plotRentNow()) // ₱275 × 115% = 316.25
        val value = s.propertyValue(s.p())
        assertEquals(roundDiv(roundDiv(value * 115, 100) * t.landTaxPermille, 1_000), s.landTax(s.p()))
        assertTrue(s.landTax(s.p()) > world(level = TownLevel.TOWN).landTax(s.p()))
        // After the council's rate, before inflation.
        val rated = s.copy(rates = mapOf(Rate.STALL_RENT to 120, Rate.PLOT_RENT to 80))
        assertEquals(roundDiv(roundDiv(t.stallRent * 120, 100) * 115, 100), rated.stallRentNow())
        assertEquals(roundDiv(roundDiv(t.plotRentPerSeason * 80, 100) * 115, 100), rated.plotRentNow())
        val inflated = s.copy(priceIndexPermille = 1_100)
        assertEquals(
            roundDiv(inflated.inflated(roundDiv(value * 115, 100)) * t.landTaxPermille, 1_000),
            inflated.landTax(inflated.p()),
        )
        // A night pays the stall rent risen; a season's first night the plots' rent too.
        assertEquals(s.stallRentNow(), s.night().lastNight?.players?.first()?.rent)
        val firstDay = world(day = 29)
        assertEquals(
            firstDay.stallRentNow() + 2 * firstDay.plotRentNow(),
            firstDay.night().lastNight?.players?.first()?.rent,
        )
    }

    @Test
    fun risingCostsStartOnceAndEndTheNightAffordableHousingIsBuilt() {
        var s = world().night()
        assertEquals(PainsNight(risingCosts = true, started = listOf(GrowingPain.COSTS)), s.lastNight?.pains)
        assertEquals(listOf(listOf("costs", "started")), s.painNotices())
        assertEquals(setOf(GrowingPain.COSTS), s.painsRunning)
        // The next night: still running, no notice.
        s = s.nextNight()
        assertEquals(PainsNight(risingCosts = true), s.lastNight?.pains)
        assertTrue(s.painNotices().isEmpty())
        // Affordable housing finishes tonight: the costs end with it.
        val today = s.date.day
        s = s.copy(
            townProject = ProjectRun(
                TownProject.AFFORDABLE_HOUSING,
                funded = 200_000,
                startedOn = today - 20,
                buildingFrom = today - 13,
                doneOn = today,
            ),
        ).at(Clock.at(9, 0))
        assertTrue(s.risingCosts())
        s = s.night()
        assertTrue(TownProject.AFFORDABLE_HOUSING in s.projects)
        assertEquals(PainsNight(ended = listOf(GrowingPain.COSTS)), s.lastNight?.pains)
        assertEquals(listOf(listOf("costs", "ended")), s.painNotices())
        assertFalse(s.risingCosts())
        assertEquals(s.tunables.stallRent, s.stallRentNow())
        // Then nothing more.
        s = s.nextNight()
        assertNull(s.lastNight?.pains)
        assertTrue(s.painNotices().isEmpty())
    }

    @Test
    fun theSwitchTurnsThemOffAndOn() {
        var s = world().night().at(Clock.at(9, 0))
        val clock = s.p().clock
        s = s.act(Action.SetGrowingPains(false))
        assertEquals(clock, s.p().clock)
        assertFalse(s.tunables.government.town.pains.enabled)
        assertFalse(s.painsActive())
        assertEquals(s.tunables.stallRent, s.stallRentNow())
        s = s.night()
        assertEquals(PainsNight(ended = listOf(GrowingPain.COSTS)), s.lastNight?.pains)
        assertEquals(listOf(listOf("costs", "ended")), s.painNotices())
        s = s.at(Clock.at(9, 0)).act(Action.SetGrowingPains(true)).night()
        assertEquals(listOf(listOf("costs", "started")), s.painNotices())
        // Off from the start: nothing at City level.
        val off = world().switched(false).night()
        assertNull(off.lastNight?.pains)
        assertEquals(off.tunables.plotRentPerSeason, off.plotRentNow())
    }

    @Test
    fun onlyHumansAndOnAServerOnlyTheHostSwitchThem() {
        val solo = GameState.newSolo(seed = 3, role = Role.FARMER)
        val neighbour = solo.players.first { !it.human }
        assertEquals(Rejection.HumansOnly, solo.refused(Action.SetGrowingPains(false), neighbour.id))
        val human = solo.players.first { it.human }
        assertFalse(solo.act(Action.SetGrowingPains(false), human.id).tunables.government.town.pains.enabled)
        // A server: the host's player switches them, another player is refused.
        val world = GameState.newServer(seed = 7, humans = listOf(Role.FARMER))
        val withDevice = world.copy(
            players = world.players.map {
                if (it.id ==
                    "p1"
                ) {
                    it.copy(deviceId = "host")
                } else {
                    it
                }
            },
        )
        val hosted = reduce(withDevice, Action.SetHost("host", DEFAULT_MAX_PLAYERS)).state
        val joined = reduce(
            hosted,
            Action.JoinWorld("phone-a", "Mara", Role.VENDOR, listOf("body/5"), Pronoun.SHE),
        ).state
        val mara = joined.playerFor("phone-a")!!
        assertEquals(Rejection.NotHost, joined.refused(Action.SetGrowingPains(false), mara.id))
        assertEquals(Rejection.NotHost, joined.setGrowingPainsRefusal(mara.id))
        assertNull(joined.setGrowingPainsRefusal("p1"))
        assertFalse(joined.act(Action.SetGrowingPains(false), "p1").tunables.government.town.pains.enabled)
    }

    @Test
    fun theCityProjectsAreClosedBelowCity() {
        val city = GovernmentTunables.CITY_PROJECTS.keys
        listOf(TownLevel.VILLAGE, TownLevel.TOWN).forEach { level ->
            val s = world(level = level)
            city.forEach { assertFalse(s.projectOpen(it), "$it at $level") }
            assertTrue(s.projectsNext().none { it in city })
        }
        // At City every one opens; the AI Chief reaches them after everything else is built.
        val s = world()
        city.forEach { assertTrue(s.projectOpen(it)) }
        assertEquals(city.toList(), s.projectsNext().takeLast(3))
        val allElse = s.tunables.government.projectOrder.filter { it !in city }.toSet()
        assertEquals(TownProject.NEW_TERMINAL, s.copy(projects = allElse).nextToStart())
        assertEquals(TownProject.NEW_TERMINAL, s.copy(projects = allElse).projectsNext().first())
        // A Town never starts one.
        assertNull(world(level = TownLevel.TOWN).copy(projects = allElse).nextToStart())
    }

    @Test
    fun painsSurviveASaveAndAVersion85SaveMigrates() {
        val state = world().night()
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(92, SaveCodec.CURRENT_VERSION)
        // A version 85 save: no City rows in the projects or the order, no pains numbers, nothing running.
        val fresh = world()
        val root = Json.parseToJsonElement(SaveCodec.encode(fresh)).jsonObject
        val saved = root.getValue("state").jsonObject
        val tunables = saved.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val cityNames = GovernmentTunables.CITY_PROJECTS.keys.map { it.name }.toSet()
        // A saved project row of the same key is kept: the new terminal's priced differently.
        val projects = government.getValue("projects").jsonObject.filterKeys { it !in cityNames }
        val order = government.getValue("projectOrder").jsonArray.filter { it.jsonPrimitive.content !in cityNames }
        val oldGovernment = JsonObject(
            government + ("projects" to JsonObject(projects)) + ("projectOrder" to JsonArray(order)) +
                ("town" to JsonObject(town - "pains")),
        )
        fun v85(withGovernment: JsonObject): String {
            val oldTunables = JsonObject(tunables + ("government" to withGovernment))
            val oldState = JsonObject(saved - "painsRunning" + ("tunables" to oldTunables))
            return JsonObject(root + ("version" to JsonPrimitive(85)) + ("state" to oldState)).toString()
        }
        val decoded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v85(oldGovernment)))
        assertEquals(85, decoded.fromVersion)
        assertEquals(fresh, decoded.state)
        // A saved row of a City project's key and an order already listing one are kept.
        val dearer = Json.encodeToJsonElement(
            ProjectSpec.serializer(),
            ProjectSpec(99_000, ProjectSize.MEDIUM, 7, townLevel = TownLevel.CITY),
        )
        val custom = JsonObject(
            oldGovernment + ("projects" to JsonObject(projects + ("NEW_TERMINAL" to dearer))) +
                ("projectOrder" to JsonArray(order + JsonPrimitive("WASTE_FACILITY"))),
        )
        val keptGov = assertIs<DecodeResult.Ok>(SaveCodec.decode(v85(custom))).state.tunables.government
        assertEquals(99_000L, keptGov.projects.getValue(TownProject.NEW_TERMINAL).costPesos)
        assertEquals(
            listOf(TownProject.WASTE_FACILITY, TownProject.NEW_TERMINAL, TownProject.AFFORDABLE_HOUSING),
            keptGov.projectOrder.takeLast(3),
        )
        assertTrue(keptGov.town.pains.enabled)
    }
}
