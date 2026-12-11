package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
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
 * CTL-995: town levels (Village → Town → City, one a night, never down), the growth pace, SetGrowthPace, the town jobs
 * and save 66.
 */
class TownLevelsTest {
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

    private val townThree = TownTunables.DEFAULT_TOWN_PROJECTS.toSet()

    /** Three village projects marked legacy (CTL-997 adds the real rows), so a City can be tested now. */
    private val legacyThree = setOf(TownProject.WAITING_SHED, TownProject.FISHING_PIER, TownProject.BASKETBALL_COURT)

    /**
     * A calm farmer on [day] (40: Rainy 12, not a season's first night) at 09:00, the world at [population] with
     * [projects] built, the AI Chief off, no weather or events, and [legacyThree] marked legacy in the tunables.
     */
    private fun world(
        day: Int = 40,
        population: Int = 120,
        projects: Set<TownProject> = emptySet(),
        level: TownLevel = TownLevel.VILLAGE,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val g = farmer.tunables.government
        val specs = g.projects.mapValues { (project, spec) -> spec.copy(legacy = project in legacyThree) }
        return farmer.copy(
            date = GameDate(day),
            forecast = emptyList(),
            population = population,
            projects = projects,
            townLevel = level,
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = g.copy(aiChiefBuilds = false, projects = specs),
            ),
        ).withPlayer { it.copy(plots = emptyList(), clock = Clock.at(9, 0), inventory = Inventory()) }
    }

    @Test
    fun theNumbers() {
        val town = Balance.DEFAULT.government.town
        assertEquals(300, town.townPopulation)
        assertEquals(
            listOf(TownProject.QUARRY_ROAD, TownProject.PUBLIC_SCHOOL, TownProject.HEALTH_CENTER),
            town.townProjects,
        )
        assertEquals(1_000, town.cityPopulation)
        assertEquals(3, town.cityLegacyProjects)
        assertEquals(50, town.pacePercent(GrowthPace.SLOW))
        assertEquals(100, town.pacePercent(GrowthPace.NORMAL))
        assertEquals(150, town.pacePercent(GrowthPace.FAST))
        assertEquals(listOf(Clock.at(11, 0), Clock.at(17, 0)), town.townJobStarts[Job.RESTAURANT])
        assertEquals(listOf(Clock.at(8, 0), Clock.at(13, 0)), town.townJobStarts[Job.REPAIR_SHOP])
        // No village project is legacy; CTL-997's five are.
        assertEquals(
            GovernmentTunables.LEGACY_PROJECTS.keys,
            Balance.DEFAULT.government.projects.filterValues { it.legacy }.keys,
        )
        val fresh = GameState.newFarmer(seed = 1)
        assertEquals(TownLevel.VILLAGE, fresh.townLevel)
        assertEquals(1, fresh.townLevelSince)
        assertEquals(GrowthPace.NORMAL, fresh.growthPace)
    }

    @Test
    fun aVillageBecomesATownWithEveryCondition() {
        val after = world(population = 300, projects = townThree).night()
        assertEquals(TownLevel.TOWN, after.townLevel)
        assertEquals(41, after.townLevelSince)
        assertEquals(TownLevel.TOWN, after.lastNight!!.townLevelUp)
        val notice = after.p().inbox.single { it.kind == NoticeKind.TOWN_LEVEL }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("TOWN"), notice.args)
        assertEquals(41, notice.day)
        // The next night: still a Town, nothing new.
        val again = after.nextNight()
        assertEquals(TownLevel.TOWN, again.townLevel)
        assertEquals(41, again.townLevelSince)
        assertNull(again.lastNight!!.townLevelUp)
        assertEquals(1, again.p().inbox.count { it.kind == NoticeKind.TOWN_LEVEL })
    }

    @Test
    fun eachMissingConditionKeepsAVillage() {
        val short = world(population = 299, projects = townThree).night()
        assertEquals(TownLevel.VILLAGE, short.townLevel)
        assertNull(short.lastNight!!.townLevelUp)
        assertTrue(short.p().inbox.none { it.kind == NoticeKind.TOWN_LEVEL })
        townThree.forEach { missing ->
            val after = world(population = 300, projects = townThree - missing + legacyThree).night()
            assertEquals(TownLevel.VILLAGE, after.townLevel, "without $missing")
        }
    }

    @Test
    fun aTownBecomesACityWithEveryCondition() {
        val all = townThree + legacyThree
        val city = world(population = 1_000, projects = all, level = TownLevel.TOWN).night()
        assertEquals(TownLevel.CITY, city.townLevel)
        assertEquals(TownLevel.CITY, city.lastNight!!.townLevelUp)
        assertEquals(listOf("CITY"), city.p().inbox.single { it.kind == NoticeKind.TOWN_LEVEL }.args)
        assertEquals(3, city.legacyProjectsBuilt())
        // Each missing: 999 residents, or two legacy projects.
        assertEquals(TownLevel.TOWN, world(population = 999, projects = all, level = TownLevel.TOWN).night().townLevel)
        legacyThree.forEach { missing ->
            val after = world(population = 1_000, projects = all - missing, level = TownLevel.TOWN).night()
            assertEquals(TownLevel.TOWN, after.townLevel, "without $missing")
        }
        // A City is the top.
        assertEquals(TownLevel.CITY, city.nextNight().townLevel)
        assertFalse(city.nextTownLevelMet())
    }

    @Test
    fun oneLevelANight() {
        val first = world(population = 1_000, projects = townThree + legacyThree).night()
        assertEquals(TownLevel.TOWN, first.townLevel)
        assertEquals(TownLevel.TOWN, first.lastNight!!.townLevelUp)
        val second = first.nextNight()
        assertEquals(TownLevel.CITY, second.townLevel)
        assertEquals(42, second.townLevelSince)
        assertEquals(TownLevel.CITY, second.lastNight!!.townLevelUp)
    }

    @Test
    fun neverBackDown() {
        val town = world(population = 120, level = TownLevel.TOWN).night()
        assertEquals(TownLevel.TOWN, town.townLevel)
        assertNull(town.lastNight!!.townLevelUp)
        assertEquals(TownLevel.CITY, world(population = 120, level = TownLevel.CITY).night().townLevel)
    }

    @Test
    fun aTownGrowsPastTheVillageCeiling() {
        val village = world(population = 300)
        assertEquals(300, village.populationCeiling)
        assertEquals(300, village.completeProject(ProjectSize.BIG).population)
        val town = world(population = 300, level = TownLevel.TOWN)
        assertEquals(1_000, town.populationCeiling)
        assertEquals(340, town.completeProject(ProjectSize.BIG).population)
        assertEquals(3_000, world(level = TownLevel.CITY).populationCeiling)
    }

    /** The night of day 57 (Typhoon 1, a season's first night) after a season averaging prosperity 100. */
    private fun grownAt(pace: GrowthPace, population: Int = 250): Int = world(day = 57, population = population)
        .copy(growthPace = pace, prosperitySum = 2_800, prosperityNights = 28)
        .night().population

    @Test
    fun theGrowthPaceMultipliesTheSeasonsGrowth() {
        // 3% of 250 is 7 (7.5 rounded down) at NORMAL; SLOW 50% of it is 3.5 → 4, FAST 150% 10.5 → 11 (half up).
        assertEquals(257, grownAt(GrowthPace.NORMAL))
        assertEquals(254, grownAt(GrowthPace.SLOW))
        assertEquals(261, grownAt(GrowthPace.FAST))
        // Still capped at the level's ceiling.
        assertEquals(300, grownAt(GrowthPace.FAST, population = 295))
    }

    @Test
    fun setGrowthPaceIsAWorldSettingForHumans() {
        val s = world()
        val set = s.act(Action.SetGrowthPace(GrowthPace.FAST))
        assertEquals(GrowthPace.FAST, set.growthPace)
        assertEquals(s.p().clock, set.p().clock)
        assertEquals(s.p().stamina, set.p().stamina)
        assertEquals(GrowthPace.SLOW, set.act(Action.SetGrowthPace(GrowthPace.SLOW)).growthPace)
        assertEquals(
            Rejection.HumansOnly,
            s.withPlayer { it.copy(human = false) }.refused(Action.SetGrowthPace(GrowthPace.FAST)),
        )
    }

    @Test
    fun theTownJobsOpenAtTown() {
        val village = world().at(Clock.at(11, 0))
        assertEquals(Rejection.JobNotOpen(TownLevel.TOWN), village.refused(Action.WorkShift(Job.RESTAURANT)))
        assertEquals(
            Rejection.JobNotOpen(TownLevel.TOWN),
            village.at(Clock.at(8, 0)).refused(Action.WorkShift(Job.REPAIR_SHOP)),
        )
        val town = village.copy(townLevel = TownLevel.TOWN)
        val worked = town.act(Action.WorkShift(Job.RESTAURANT))
        val t = town.tunables
        val pay = t.shiftPay(town.p().level(Skill.LABOR), town.p().role, town.wageIndexPermille)
        assertEquals(pay, worked.p().wagesDue)
        assertEquals(1, worked.p().shiftsToday)
        assertTrue(worked.p().skillMilliXp.getValue(Skill.LABOR) > town.p().skillMilliXp[Skill.LABOR] ?: 0)
        assertEquals(Clock.at(11, 0) + t.shiftCost(town.p().level(Skill.LABOR)).minutes, worked.p().clock)
        // Only at their start times.
        assertIs<Rejection.NotAStartTime>(town.at(Clock.at(12, 0)).refused(Action.WorkShift(Job.RESTAURANT)))
        assertNull(town.at(Clock.at(13, 0)).refused(Action.WorkShift(Job.REPAIR_SHOP)))
        // Paid tonight as a side job.
        val paid = worked.night()
        assertEquals(pay, paid.lastNight!!.players.single().flows[MoneyFlow.SALARY])
    }

    @Test
    fun theBrainsNeverSeeTheTownJobs() {
        assertFalse(Job.RESTAURANT in Balance.DEFAULT.shiftStarts)
        assertFalse(Job.REPAIR_SHOP in Balance.DEFAULT.shiftStarts)
        assertEquals(TownLevel.TOWN, Job.RESTAURANT.townLevel)
        assertNull(Job.PORTER.townLevel)
    }

    @Test
    fun levelsAndThePaceSurviveASave() {
        val state = world(population = 300, projects = townThree).act(Action.SetGrowthPace(GrowthPace.SLOW)).night()
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        assertEquals(77, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aVersion65SaveIsAVillageAtTheNormalPace() {
        val played = world(population = 300, projects = townThree).act(Action.SetGrowthPace(GrowthPace.FAST)).night()
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val old = JsonObject(state - "townLevel" - "townLevelSince" - "growthPace")
        val v65 = JsonObject(root + ("version" to JsonPrimitive(65)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v65.toString()))
        assertEquals(65, loaded.fromVersion)
        assertEquals(TownLevel.VILLAGE, loaded.state.townLevel)
        assertEquals(1, loaded.state.townLevelSince)
        assertEquals(GrowthPace.NORMAL, loaded.state.growthPace)
        // The next night lifts it, its conditions met.
        assertEquals(TownLevel.TOWN, loaded.state.at(Clock.at(9, 0)).night().townLevel)
    }
}
