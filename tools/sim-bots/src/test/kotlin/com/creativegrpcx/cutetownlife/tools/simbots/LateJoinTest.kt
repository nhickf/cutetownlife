package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.villageCeiling
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LateJoinTest {
    @Test
    fun latejoinAddsAHumanEvery14DaysUpToEight() {
        val scenario = Scenarios.named("latejoin")
        assertEquals(8, scenario.actors.size)
        assertTrue(scenario.actors.all { it.kind == Kind.HUMAN })
        assertEquals(listOf(1, 15, 29, 43, 57, 71, 85, 99), scenario.actors.map { it.joinDay })
        assertEquals(
            listOf(
                Role.FARMER,
                Role.VENDOR,
                Role.BUTCHER,
                Role.WORKER,
                Role.FARMER,
                Role.VENDOR,
                Role.BUTCHER,
                Role.WORKER,
            ),
            scenario.actors.map { it.role },
        )
    }

    @Test
    fun joinersArriveOnTheirDayWithTheGrantAndTheFactorRatchets() {
        val run = runWorld(Scenarios.named("latejoin"), seeds = 1, years = 2, daily = true).single()
        val world = run.world
        assertEquals(8, world.state.players.size)
        world.seats.forEach { actor ->
            assertEquals(actor.spec.joinDay, actor.bot.log.first().date.day, actor.playerId)
        }
        // The grant: what the night of the join day booked as JOIN_GRANT, for every joiner but the first player.
        val grants = run.recorder.days.records().filter { it.getValue("flow_join_grant") != "0" }
        assertEquals((2..8).map { "p$it" }, grants.map { it.getValue("actor") })
        assertTrue(grants.all { it.getValue("flow_join_grant").toLong() > 0 }, "$grants")
        // Eight humans by year 2, all still playing (the butchers sell their eggs and meat since CTL-308): a factor
        // of 3.33, and the village ceiling with it.
        assertEquals(10, world.state.sizeFactorThirds)
        assertEquals(1_000, world.state.villageCeiling)
        // The CSVs cover joiners from their join day only.
        val firstDays = run.recorder.days.records().groupBy {
            it.getValue("actor")
        }.mapValues { (_, rows) -> rows.first() }
        world.seats.forEach { actor ->
            assertEquals(actor.spec.joinDay.toString(), firstDays.getValue(actor.playerId)["day"])
        }
        assertEquals(0, world.seats.sumOf { it.bot.rejections.size })
    }

    @Test
    fun scheduledProjectsGrowThePopulation() {
        val scenario = Scenarios.named("solo-projects")
        assertEquals(6, scenario.projects.size)
        val withProjects = runWorld(scenario, seeds = 1, years = 2).single().world.state
        val without = runWorld(Scenarios.named("solo"), seeds = 1, years = 2).single().world.state
        assertTrue(withProjects.population in 280..300, "${withProjects.population}")
        assertTrue(without.population in 130..150, "${without.population}")
        assertEquals(300, withProjects.villageCeiling)
    }

    @Test
    fun aScenarioNeedsSomeoneOnDayOneAndSensibleDays() {
        fun bad(actors: String, extra: String = "") = assertFailsWith<ScenarioException> {
            Scenarios.parse("bad.json", """{ "name": "bad", "years": 1, "seeds": 1, $extra "actors": [ $actors ] }""")
        }.message.orEmpty()
        assertTrue("joinDay" in bad("""{ "kind": "HUMAN", "role": "FARMER", "joinDay": 0 }"""))
        assertTrue("day 1" in bad("""{ "kind": "HUMAN", "role": "FARMER", "joinDay": 5 }"""))
        assertTrue(
            "projects" in
                bad(
                    """{ "kind": "HUMAN", "role": "FARMER" }""",
                    extra = """"projects": [ { "day": 0, "size": "BIG" } ],""",
                ),
        )
        assertFailsWith<ScenarioException> {
            Scenarios.parse(
                "bad.json",
                """{ "name": "bad", "years": 1, "seeds": 1, "projects": [ { "day": 3, "size": "HUGE" } ],
                    "actors": [ { "kind": "HUMAN", "role": "FARMER" } ] }""",
            )
        }
    }

    @Test
    fun soloIsTheGamesNewSoloWorldAndItsNeighborsPlayFirst() {
        // The runner's solo world is the game's (CTL-313): the human farmer and the 4 Normal neighbors.
        assertEquals(
            GameState.newSolo(seed = 1, role = Role.FARMER),
            World.start(Scenarios.named("solo").actors, seed = 1),
        )
        assertEquals(
            GameState.newSolo(seed = 1, role = Role.FARMER, difficulty = Difficulty.HARD),
            World.start(Scenarios.named("solo-hard").actors, seed = 1),
        )
        // Every day the neighbors play first, in seat order, then the humans (rotating).
        val world = World(Scenarios.named("server-4").actors, seed = 1)
        (0..5).forEach { day -> assertEquals("p5", world.order(day).first().playerId) }
        assertEquals(
            listOf("p2", "p3", "p4", "p5", "p1"),
            World(Scenarios.named("solo").actors, seed = 1).order(3).map {
                it.playerId
            },
        )
    }

    @Test
    fun theWorldStartsSizedForItsHumansOnly() {
        val solo = World.start(Scenarios.named("solo").actors, seed = 1) // 1 human, 4 neighbors
        assertEquals(3, solo.sizeFactorThirds)
        assertEquals(120, solo.population)
        val eight = World.start(Scenarios.named("server-8").actors, seed = 1)
        assertEquals(10, eight.sizeFactorThirds)
        assertEquals(400, eight.population)
        assertEquals(1, World.start(Scenarios.named("latejoin").actors, seed = 1).players.size)
        assertEquals(GameDate.FIRST, eight.date)
        assertTrue(MoneyFlow.JOIN_GRANT in MoneyFlow.entries)
    }
}
