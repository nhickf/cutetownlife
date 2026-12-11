package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-997: the legacy projects: closed before Town and year 2, the AI Chief's order after the village list, inflation,
 * the demand bonus, the donors kept for the plaque, and save 67.
 */
class LegacyProjectsTest {
    private val village = GovernmentTunables.DEFAULT_PROJECTS.filterValues { !it.legacy }.keys
    private val legacy = GovernmentTunables.LEGACY_PROJECTS.keys.toList()

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.night(): GameState =
        players.filter { it.bedtime == null }.map { it.id }.fold(this) { s, id -> s.act(Action.Sleep, id) }

    /**
     * A calm farmer at 09:00 on [day] (120: year 2, Dry 8; 40: year 1) at [level], every village project built,
     * the AI Chief building when [aiChief], no weather or events, the term ending at year 2's end.
     */
    private fun world(
        day: Int = 120,
        level: TownLevel = TownLevel.TOWN,
        projects: Set<TownProject> = village,
        aiChief: Boolean = false,
        fund: Long = 0,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(day),
            forecast = emptyList(),
            population = 400,
            projects = projects,
            townLevel = level,
            villageFund = fund,
            economyEvents = emptyList(),
            offices = farmer.offices.copy(termEnds = 2 * GameDate.DAYS_PER_YEAR),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = aiChief),
            ),
        ).withPlayer { it.copy(plots = emptyList(), clock = Clock.at(9, 0), inventory = Inventory()) }
    }

    @Test
    fun theRows() {
        val g = Balance.DEFAULT.government
        assertEquals(
            listOf(
                TownProject.CENTRAL_PARK,
                TownProject.OWN_FESTIVAL,
                TownProject.FOUNDERS_STATUE,
                TownProject.SPORTS_COURT,
                TownProject.BEACH_RESORT,
            ),
            legacy,
        )
        assertEquals(
            listOf(200_000L, 250_000L, 300_000L, 400_000L, 1_000_000L),
            legacy.map { g.projects.getValue(it).costPesos },
        )
        legacy.forEach {
            assertEquals(
                ProjectSpec(g.projects.getValue(it).costPesos, ProjectSize.BIG, 14, legacy = true),
                g.projects[it],
            )
            assertTrue(g.isLegacy(it))
        }
        assertEquals(2, g.town.legacyDemandPercent)
        assertEquals(2, g.town.legacyFromYear)
    }

    @Test
    fun closedBeforeTownAndYearTwo() {
        val villageYear2 = world(level = TownLevel.VILLAGE)
        val townYear1 = world(day = 100)
        val open = world()
        listOf(villageYear2, townYear1).forEach { state ->
            assertEquals(false, state.legacyOpen())
            assertTrue(state.projectsNext().isEmpty(), "${state.projectsNext()}")
            assertEquals(false, state.projectOpen(TownProject.CENTRAL_PARK))
            // A village project stays open.
            assertTrue(state.projectOpen(TownProject.QUARRY_ROAD))
        }
        assertTrue(open.legacyOpen())
        assertEquals(legacy, open.projectsNext())
        // Open at a City too.
        assertTrue(world(level = TownLevel.CITY).legacyOpen())
    }

    @Test
    fun aClosedLegacyProjectIsNotAProjectForTheChiefAndAPromise() {
        val closed = world(day = 100).let { it.copy(offices = it.offices.copy(chief = Holder.Player("p1"))) }
        val chief = closed.players.first()
        assertEquals(
            Rejection.NotAProject(TownProject.CENTRAL_PARK),
            closed.proposeRefusal(chief, Change.NextProject(TownProject.CENTRAL_PARK)),
        )
        assertEquals(
            Rejection.NotAProject(TownProject.BEACH_RESORT),
            closed.fileRefusal(chief, Seat.COUNCILOR, TownProject.BEACH_RESORT),
        )
        val open = world().let { it.copy(offices = it.offices.copy(chief = Holder.Player("p1"))) }
        assertNull(open.proposeRefusal(chief, Change.NextProject(TownProject.CENTRAL_PARK)))
        assertNull(open.fileRefusal(chief, Seat.COUNCILOR, TownProject.BEACH_RESORT))
    }

    @Test
    fun theAiChiefTakesThemAfterTheVillageOrderCheapestFirst() {
        // Closed (year 1): nothing left to start.
        assertNull(world(day = 100, aiChief = true).night().townProject)
        // A village project still unbuilt goes first.
        val oneLeft = world(aiChief = true, projects = village - TownProject.COVERED_MARKET).night()
        assertEquals(TownProject.COVERED_MARKET, oneLeft.townProject?.project)
        // Then the legacy ones in their order.
        assertEquals(TownProject.CENTRAL_PARK, world(aiChief = true).night().townProject?.project)
        val parkBuilt = world(aiChief = true, projects = village + TownProject.CENTRAL_PARK).night()
        assertEquals(TownProject.OWN_FESTIVAL, parkBuilt.townProject?.project)
    }

    @Test
    fun theCostIsInflated() {
        val state = world().copy(priceIndexPermille = 1_100)
        assertEquals(220_000, state.projectCost(TownProject.CENTRAL_PARK))
        assertEquals(1_100_000, state.projectCost(TownProject.BEACH_RESORT))
    }

    @Test
    fun eachBuiltOneAddsToTheDaysDemandInsideTheCap() {
        val none = world()
        assertNull(none.legacyDemandPercent())
        assertEquals(100, none.demandMultiplierPercent())
        val one = world(projects = village + TownProject.CENTRAL_PARK)
        assertEquals(102, one.legacyDemandPercent())
        assertEquals(102, one.demandMultiplierPercent())
        val two = world(projects = village + TownProject.CENTRAL_PARK + TownProject.OWN_FESTIVAL)
        assertEquals(104, two.demandMultiplierPercent())
        val capped = two.copy(tunables = two.tunables.copy(maxDemandMultiplierPercent = 103))
        assertEquals(103, capped.demandMultiplierPercent())
    }

    @Test
    fun theDonorsAreKeptWhenItIsBuilt() {
        val state = world().copy(
            townProject = ProjectRun(
                project = TownProject.CENTRAL_PARK,
                funded = 200_000,
                donors = mapOf("p2" to 1_000L, "p1" to 5_000L, "p3" to 1_000L),
                startedOn = 100,
                buildingFrom = 107,
                doneOn = 120,
            ),
        )
        val after = state.night()
        assertTrue(TownProject.CENTRAL_PARK in after.projects)
        assertEquals(
            listOf(ProjectDonor("p1", 5_000), ProjectDonor("p2", 1_000), ProjectDonor("p3", 1_000)),
            after.legacyDonors[TownProject.CENTRAL_PARK],
        )
        // A village project's donors aren't kept.
        val road = world(projects = village - TownProject.QUARRY_ROAD).copy(
            townProject = ProjectRun(
                project = TownProject.QUARRY_ROAD,
                funded = 15_000,
                donors = mapOf("p1" to 500L),
                startedOn = 100,
                buildingFrom = 114,
                doneOn = 120,
            ),
        ).night()
        assertTrue(road.legacyDonors.isEmpty())
    }

    @Test
    fun legacyDonorsSurviveASave() {
        val state = world().copy(
            legacyDonors = mapOf(TownProject.CENTRAL_PARK to listOf(ProjectDonor("p1", 5_000))),
            projects = village + TownProject.CENTRAL_PARK,
        )
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(69, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aVersion66SaveGetsTheLegacyRowsAndNoDonors() {
        val played = world()
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val projects = government.getValue("projects").jsonObject
        val order = government.getValue("projectOrder") as JsonArray
        // A saved village row with a changed cost stays.
        val roadCost = JsonObject(
            projects.getValue("QUARRY_ROAD").jsonObject + ("costPesos" to JsonPrimitive(12_345)),
        )
        val oldProjects = JsonObject(
            projects.filterKeys { key -> legacy.none { it.name == key } } + ("QUARRY_ROAD" to roadCost),
        )
        val oldOrder = JsonArray(order.filter { el -> legacy.none { it.name == el.jsonPrimitive.content } })
        val oldGovernment = JsonObject(government + ("projects" to oldProjects) + ("projectOrder" to oldOrder))
        val old = JsonObject(
            state - "legacyDonors" + ("tunables" to JsonObject(tunables + ("government" to oldGovernment))),
        )
        val v66 = JsonObject(root + ("version" to JsonPrimitive(66)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v66.toString()))
        assertEquals(66, loaded.fromVersion)
        val g = loaded.state.tunables.government
        assertEquals(12_345, g.projects.getValue(TownProject.QUARRY_ROAD).costPesos)
        legacy.forEach { assertEquals(GovernmentTunables.LEGACY_PROJECTS[it], g.projects[it]) }
        assertEquals(village.toList() + legacy, g.projectOrder)
        assertTrue(loaded.state.legacyDonors.isEmpty())
        assertEquals(legacy, loaded.state.projectsNext())
    }
}
